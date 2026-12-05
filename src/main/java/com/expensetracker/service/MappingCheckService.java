package com.expensetracker.service;

import com.expensetracker.dto.EntityCheckResult;
import com.expensetracker.dto.MappingCheckResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.metamodel.EntityType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Read-only smoke test of the entity mappings. For every mapped entity it runs
 * "select count(e)" and then loads one real row, which proves that columns, enums, JSON text and
 * dates convert correctly with your data. Only SELECT statements are used.
 */
@Service
public class MappingCheckService {

    private static final Logger log = LoggerFactory.getLogger(MappingCheckService.class);

    @PersistenceContext
    private EntityManager entityManager;

    public MappingCheckResponse check() {
        List<EntityCheckResult> results = new ArrayList<>();
        for (EntityType<?> type : entityManager.getMetamodel().getEntities()) {
            results.add(checkEntity(type));
        }
        results.sort(Comparator.comparing(EntityCheckResult::entity));
        boolean allOk = results.stream().allMatch(r -> r.error() == null);
        return new MappingCheckResponse(allOk ? "OK" : "PROBLEMS_FOUND", results.size(), results);
    }

    private EntityCheckResult checkEntity(EntityType<?> type) {
        String name = type.getName();   // entity names come from our own classes, never from user input
        try {
            long rows = entityManager.createQuery("select count(e) from " + name + " e", Long.class)
                    .getSingleResult();
            boolean loaded = false;
            if (rows > 0) {
                List<?> sample = entityManager.createQuery("select e from " + name + " e", type.getJavaType())
                        .setMaxResults(1)
                        .getResultList();
                loaded = !sample.isEmpty();
            }
            return new EntityCheckResult(name, rows, loaded, null);
        } catch (RuntimeException ex) {
            log.warn("Mapping check failed for entity {}: {}", name, ex.toString());
            return new EntityCheckResult(name, -1, false, ex.getClass().getSimpleName() + " (see server log)");
        }
    }
}
