package com.hienbx.cdc.service.impl;

import com.hienbx.cdc.dto.CustomerDirectoryDto;
import com.hienbx.cdc.entity.CustomerDirectory;
import com.hienbx.cdc.repository.CustomerDirectoryRepository;
import com.hienbx.cdc.service.CustomerDirectoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CustomerDirectoryServiceImpl implements CustomerDirectoryService {

    private final CustomerDirectoryRepository repository;

    @Override
    @Transactional
    public CustomerDirectoryDto create(CustomerDirectoryDto dto) {
        if (dto.getEmail() != null && repository.findByEmail(dto.getEmail()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email already exists: " + dto.getEmail());
        }
        CustomerDirectory entity = CustomerDirectory.builder()
                .name(dto.getName())
                .email(dto.getEmail())
                .build();
        entity = repository.save(entity);
        return mapToDto(entity);
    }

    @Override
    @Transactional
    public CustomerDirectoryDto update(Long id, CustomerDirectoryDto dto) {
        CustomerDirectory entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found with id: " + id));

        if (dto.getEmail() != null && !dto.getEmail().equals(entity.getEmail())) {
            if (repository.findByEmail(dto.getEmail()).isPresent()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email already exists: " + dto.getEmail());
            }
            entity.setEmail(dto.getEmail());
        }

        entity.setName(dto.getName());
        entity = repository.save(entity);
        return mapToDto(entity);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        CustomerDirectory entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found with id: " + id));
        repository.delete(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerDirectoryDto findById(Long id) {
        CustomerDirectory entity = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found with id: " + id));
        return mapToDto(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CustomerDirectoryDto> findAll() {
        return repository.findAll().stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    private CustomerDirectoryDto mapToDto(CustomerDirectory entity) {
        return CustomerDirectoryDto.builder()
                .id(entity.getId())
                .name(entity.getName())
                .email(entity.getEmail())
                .build();
    }
}
