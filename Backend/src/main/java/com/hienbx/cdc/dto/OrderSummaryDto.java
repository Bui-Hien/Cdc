package com.hienbx.cdc.dto;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderSummaryDto {
    private Long id;
    private Double amount;
    private String status;
    private String customerEmail;
    private Long lastEventTime;
}
