package com.capsule.dto;

import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DailyCount {
    private String date;
    private long count;
}
