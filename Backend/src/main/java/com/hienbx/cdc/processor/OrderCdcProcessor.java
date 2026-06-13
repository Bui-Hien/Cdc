package com.hienbx.cdc.processor;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hienbx.cdc.entity.CustomerDirectory;
import com.hienbx.cdc.entity.OrderSummary;
import com.hienbx.cdc.repository.CustomerDirectoryRepository;
import com.hienbx.cdc.repository.OrderSummaryRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.annotation.Transactional;

import java.util.Iterator;
import java.util.Map;
import java.util.function.Consumer;
@Configuration
public class OrderCdcProcessor {
    private final OrderSummaryRepository orderRepository;
    private final CustomerDirectoryRepository customerRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public OrderCdcProcessor(OrderSummaryRepository orderRepository, CustomerDirectoryRepository customerRepository) {
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
    }

    @Bean
    public Consumer<String> processOrders() {
        return kafkaMessage -> {
            try {
                // 1. Phân tích gói tin JSON thô nhận được từ Debezium
                JsonNode rootNode = objectMapper.readTree(kafkaMessage);
                JsonNode payload = rootNode.get("payload");

                if (payload == null || payload.isNull()) {
                    throw new IllegalArgumentException("Bản tin lỗi cấu trúc (Payload rỗng) - Chuyển sang DLQ");
                }

                // Trích xuất thông tin định danh thời gian sự kiện gốc của Debezium (ts_ms)
                long eventTimestamp = payload.has("ts_ms") ? payload.get("ts_ms").asLong() : System.currentTimeMillis();
                String operation = payload.get("op").asText();

                // Xác định dữ liệu target chính phụ thuộc vào operation
                JsonNode targetData = "d".equals(operation) ? payload.get("before") : payload.get("after");
                if (targetData == null || targetData.isNull()) return;

                long orderId = targetData.get("id").asLong();

                // XỬ LÝ LOGIC XÓA (DELETE EVENT)
                if ("d".equals(operation)) {
                    executeDeleteLogic(orderId);
                    return;
                }

                // Gọi hàm lưu an toàn tích hợp Delta Merge Engine
                saveToPostgresSecure(orderId, payload, eventTimestamp, operation);

            } catch (Exception e) {
                System.err.println("[CRITICAL ERROR] Phát hiện Poison Pill, đang chuyển bản tin sang DLQ: " + e.getMessage());
                throw new RuntimeException("Lỗi xử lý luồng CDC, kích hoạt cơ chế cô lập DLQ", e);
            }
        };
    }

    @Transactional
    protected void saveToPostgresSecure(long id, JsonNode payload, long eventTimestamp, String operation) {
        var existingOrderOpt = orderRepository.findById(id);
        JsonNode after = payload.get("after");
        JsonNode before = payload.get("before");

        String name = after.get("cust_name").asText();
        String email = after.get("cust_email").asText();
        double amount = extractAmount(after.get("total_amount"));
        String rawStatus = after.get("status").asText();

        // Chuẩn hóa nghiệp vụ (Business Mapping Rule)
        String normalizedStatus = rawStatus;
        if ("đã xóa".equalsIgnoreCase(rawStatus) || "DELETED".equalsIgnoreCase(rawStatus)) {
            normalizedStatus = "đã xóa";
        }

        // ==========================================
        // CASE A: HAPPY PATH (Dữ liệu mới hơn hoàn toàn hoặc DB chưa tồn tại bản ghi)
        // ==========================================
        if (existingOrderOpt.isEmpty() || eventTimestamp > existingOrderOpt.get().getLastEventTime()) {

            // Đồng bộ Bảng 1: Thông tin khách hàng
            CustomerDirectory customer = customerRepository.findByEmail(email).orElse(new CustomerDirectory());
            customer.setName(name);
            customer.setEmail(email);
            customerRepository.save(customer);

            // Đồng bộ Bảng 2: Thông tin đơn hàng tóm tắt
            OrderSummary order = existingOrderOpt.orElse(new OrderSummary());
            order.setId(id);
            order.setAmount(amount);
            order.setStatus(normalizedStatus);
            order.setCustomerEmail(email);
            order.setLastEventTime(eventTimestamp); // Cập nhật mốc chặn thời gian cao nhất
            orderRepository.save(order);

            System.out.println(">>> [Happy Path] Đồng bộ toàn bộ dữ liệu mới nhất cho Order ID: " + id);
            return;
        }

        // ==========================================
        // CASE B: DỮ LIỆU ĐẾN MUỘN / SAI LỆCH TRẬT TỰ (eventTimestamp <= db.last_updated)
        // ==========================================
        OrderSummary dbOrder = existingOrderOpt.get();

        // B1: Trường hợp sự kiện INSERT ("c") đến muộn hơn các lệnh UPDATE khác
        if ("c".equals(operation)) {
            System.out.println(">>> [Delta Merge] Bản tin INSERT gốc đến muộn. Tiến hành điền chỗ trống...");
            boolean isUpdated = false;
            // Chỉ bù đắp thông tin nền nếu database đang trống rỗng do lệnh UPDATE vội vã trước đó gây ra
            if (dbOrder.getCustomerEmail() == null) {
                dbOrder.setCustomerEmail(email);
                isUpdated = true;
            }
            if (isUpdated) orderRepository.save(dbOrder);
            return;
        }

        // B2: Trường hợp lệnh UPDATE ("u") chạy lạc dòng thời gian
        if ("u".equals(operation)) {
            System.out.println(">>> [Delta Merge] Phát hiện lệnh UPDATE cũ lạc trật tự. Tiến hành quét vết đổi...");
            boolean databaseUpdated = false;

            // Quét động qua toàn bộ cấu trúc các trường xuất hiện trong JSON của Debezium
            Iterator<Map.Entry<String, JsonNode>> fields = after.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                String fieldName = field.getKey();

                if ("id".equals(fieldName)) continue;

                JsonNode beforeValue = before.get(fieldName);
                JsonNode afterValue = field.getValue();

                // Xác định trường dữ liệu có thực sự xảy ra sự biến động trong bản tin cũ hay không
                if (beforeValue != null && !beforeValue.equals(afterValue)) {

                    // Xét riêng trường TRẠNG THÁI (status)
                    if ("status".equals(fieldName)) {
                        String mappedBeforeStatus = "đang dùng";
                        if ("đã xóa".equalsIgnoreCase(beforeValue.asText()) || "DELETED".equalsIgnoreCase(beforeValue.asText())) {
                            mappedBeforeStatus = "đã xóa";
                        }

                        String mappedAfterStatus = "đang dùng";
                        if ("đã xóa".equalsIgnoreCase(afterValue.asText()) || "DELETED".equalsIgnoreCase(afterValue.asText())) {
                            mappedAfterStatus = "đã xóa";
                        }

                        // Điều kiện đắp bù: Giá trị hiện tại của DB vẫn trùng khớp với giá trị "trước đó" của bản tin cũ
                        if (dbOrder.getStatus().equals(mappedBeforeStatus)) {
                            dbOrder.setStatus(mappedAfterStatus);
                            databaseUpdated = true;
                            System.out.println("   -> [Bù đắp thành công] Trường 'status' chuyển đổi bù: " + mappedAfterStatus);
                        }
                    }

                    // Xét riêng trường SỐ TIỀN (total_amount)
                    else if ("total_amount".equals(fieldName)) {
                        double beforeAmount = extractAmount(beforeValue);
                        double afterAmount = extractAmount(afterValue);
                        if (dbOrder.getAmount() == beforeAmount) {
                            dbOrder.setAmount(afterAmount);
                            databaseUpdated = true;
                            System.out.println("   -> [Bù đắp thành công] Trường 'amount' chuyển đổi bù: " + afterAmount);
                        }
                    }
                }
            }

            if (databaseUpdated) {
                // TUYỆT ĐỐI KHÔNG ghi đè lại last_updated_event_time tổng, vì mốc trong DB vẫn là mốc tương lai lớn nhất
                orderRepository.save(dbOrder);
            } else {
                System.out.println("   -> [Bỏ qua hoàn toàn] Không có trường hợp nào hợp lệ. Dữ liệu trong DB thực tế đã mới hơn.");
            }
        }
    }

    @Transactional
    protected void executeDeleteLogic(long id) {
        if (orderRepository.existsById(id)) {
            orderRepository.deleteById(id);
            System.out.println(">>> [Xử lý Xóa thành công] Đã xóa đơn hàng ID " + id + " khỏi PostgreSQL");
        }
    }

    private double extractAmount(JsonNode amountNode) {
        if (amountNode == null || amountNode.isNull()) {
            return 0.0;
        }
        if (amountNode.isNumber()) {
            return amountNode.asDouble();
        }
        String textValue = amountNode.asText();
        if (textValue == null || textValue.trim().isEmpty()) {
            return 0.0;
        }
        try {
            return Double.parseDouble(textValue);
        } catch (NumberFormatException e) {
            try {
                byte[] decodedBytes = java.util.Base64.getDecoder().decode(textValue);
                // MySQL DECIMAL(10,2) has a scale of 2
                return new java.math.BigDecimal(new java.math.BigInteger(decodedBytes), 2).doubleValue();
            } catch (Exception ex) {
                System.err.println("Lỗi giải mã Base64 cho trường amount: " + ex.getMessage());
                return 0.0;
            }
        }
    }
}