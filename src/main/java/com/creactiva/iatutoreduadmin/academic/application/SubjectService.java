package com.creactiva.iatutoreduadmin.academic.application;

import com.creactiva.iatutoreduadmin.academic.application.port.out.AcademicPlanPort;
import com.creactiva.iatutoreduadmin.academic.application.port.out.SubjectPort;
import com.creactiva.iatutoreduadmin.academic.domain.Subject;
import com.creactiva.iatutoreduadmin.shared.exception.ApiException;
import com.creactiva.iatutoreduadmin.shared.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class SubjectService {
    private final SubjectPort subjects;
    private final AcademicPlanPort plans;
    private final AcademicAccessPolicy access;

    public SubjectService(SubjectPort subjects, AcademicPlanPort plans, AcademicAccessPolicy access) {
        this.subjects = subjects;
        this.plans = plans;
        this.access = access;
    }

    @Transactional(readOnly = true)
    public List<Subject> list() {
        return subjects.findAll();
    }

    @Transactional(readOnly = true)
    public Subject get(Integer id) {
        return subjects.findById(id).orElseThrow(this::notFound);
    }

    @Transactional
    public Subject create(CurrentUser user, String name, String educationLevel) {
        access.requireAdmin(user);
        return subjects.save(new Subject(null, name.trim(), educationLevel.trim()));
    }

    @Transactional
    public Subject update(CurrentUser user, Integer id, String name, String educationLevel) {
        access.requireAdmin(user);
        get(id);
        return subjects.save(new Subject(id, name.trim(), educationLevel.trim()));
    }

    @Transactional
    public void delete(CurrentUser user, Integer id) {
        access.requireAdmin(user);
        get(id);
        if (plans.isSubjectInUse(id)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "La materia esta asignada a uno o mas planes academicos.");
        }
        subjects.deleteById(id);
    }

    private ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "No se encontro la materia.");
    }
}
