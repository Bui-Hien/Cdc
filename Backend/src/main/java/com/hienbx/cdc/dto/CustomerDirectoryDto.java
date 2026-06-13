package com.hienbx.cdc.dto;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CustomerDirectoryDto {
    private Long id;
    private String name;
    private String email;
}
