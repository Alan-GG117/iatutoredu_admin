package com.creactiva.iatutoreduadmin.academic.domain;

import java.math.BigDecimal;

public record Evaluation(Integer id, Integer studentId, BigDecimal score, String feedback) {
}
