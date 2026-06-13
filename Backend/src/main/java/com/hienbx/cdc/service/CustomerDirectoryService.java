package com.hienbx.cdc.service;

import com.hienbx.cdc.dto.CustomerDirectoryDto;
import java.util.List;

public interface CustomerDirectoryService {
    CustomerDirectoryDto create(CustomerDirectoryDto dto);
    CustomerDirectoryDto update(Long id, CustomerDirectoryDto dto);
    void delete(Long id);
    CustomerDirectoryDto findById(Long id);
    List<CustomerDirectoryDto> findAll();
}
