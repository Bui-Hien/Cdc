package com.hienbx.cdc.service.impl;

import com.hienbx.cdc.dto.OrderSummaryDto;
import com.hienbx.cdc.entity.OrderSummary;
import com.hienbx.cdc.repository.OrderSummaryRepository;
import com.hienbx.cdc.service.OrderSummaryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OrderSummaryServiceImpl implements OrderSummaryService {

    private final OrderSummaryRepository repository;

    @Override
    @Transactional
    public OrderSummaryDto create(OrderSummaryDto dto) {
        if (dto.getId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "ID must be provided for OrderSummary (manual assignment)");
        }
        if (repository.existsById(dto.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "OrderSummary with id " + dto.getId() + " already exists");
        }
        OrderSummary entity = OrderSummary.builder()
                .id(dto.getId())
                .amount(dto.getAmount())
                .status(dto.getStatus())
                .customerEmail(dto.getCustomerEmail())
                .lastEventTime(dto.getLastEventTime() != null ? dto.getLastEventTime() : 0L)
                .build();
        entity = repository.save(entity);
        return mapToDto(entity);
    }

    @Override
    @Transactional
    public OrderSummaryDto update(Long id, OrderSummaryDto dto) {
        OrderSummary entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "OrderSummary not found with id: " + id));

        entity.setAmount(dto.getAmount());
        entity.setStatus(dto.getStatus());
        entity.setCustomerEmail(dto.getCustomerEmail());
        if (dto.getLastEventTime() != null) {
            entity.setLastEventTime(dto.getLastEventTime());
        }

        entity = repository.save(entity);
        return mapToDto(entity);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        OrderSummary entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "OrderSummary not found with id: " + id));
        repository.delete(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public OrderSummaryDto findById(Long id) {
        OrderSummary entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "OrderSummary not found with id: " + id));
        return mapToDto(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrderSummaryDto> findAll() {
        return repository.findAll().stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    private OrderSummaryDto mapToDto(OrderSummary entity) {
        return OrderSummaryDto.builder()
                .id(entity.getId())
                .amount(entity.getAmount())
                .status(entity.getStatus())
                .customerEmail(entity.getCustomerEmail())
                .lastEventTime(entity.getLastEventTime())
                .build();
    }
}
