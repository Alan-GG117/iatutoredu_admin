package com.creactiva.iatutoreduadmin.academic.application.port.out;

import java.math.BigDecimal;
import java.util.Optional;

public interface ProgressPort {
    Optional<BigDecimal> findPercentage(Integer studentId);
    void savePercentage(Integer studentId, BigDecimal percentage);
}
