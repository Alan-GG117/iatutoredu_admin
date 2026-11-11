package com.creactiva.iatutoreduadmin.academic.application.port.out;

import com.creactiva.iatutoreduadmin.academic.domain.Subject;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SubjectPort {
    List<Subject> findAll();
    Optional<Subject> findById(Integer id);
    List<Subject> findAllById(Collection<Integer> ids);
    Subject save(Subject subject);
    void deleteById(Integer id);
}
