package com.hienbx.cdc.service;

import com.hienbx.cdc.dto.OrderSummaryDto;
import java.util.List;

public interface OrderSummaryService {
    OrderSummaryDto create(OrderSummaryDto dto);
    OrderSummaryDto update(Long id, OrderSummaryDto dto);
    void delete(Long id);
    OrderSummaryDto findById(Long id);
    List<OrderSummaryDto> findAll();
}
