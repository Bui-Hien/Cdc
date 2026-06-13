package com.hienbx.cdc.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;

@Entity
@Table(name = "order_summary")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderSummary {

    @Id
    @Column(name = "id")
    private Long id;

    @Column(name = "amount")
    private Double amount;

    @Column(name = "status", length = 50)
    private String status;

    @Column(name = "customer_email", length = 255)
    private String customerEmail;

    @Builder.Default
    @Column(name = "last_event_time")
    private Long lastEventTime = 0L;
}
