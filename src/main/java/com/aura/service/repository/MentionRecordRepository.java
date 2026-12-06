package com.aura.service.repository;

import com.aura.service.entity.MentionRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

/**
 * Reads over every post, live and archived (see {@link MentionRecord}), for aggregations computed in Java
 * that should span all time. Post lists stay on {@link MentionRepository}.
 */
public interface MentionRecordRepository extends JpaRepository<MentionRecord, Long> {

    @Query("SELECT m FROM MentionRecord m WHERE m.postDate >= :startDate AND m.postDate <= :endDate " +
           "AND EXISTS (SELECT e FROM m.managedEntities e WHERE e.id IN :entityIds)")
    List<MentionRecord> findByEntityIdsAndDateRange(
        @Param("entityIds") List<Long> entityIds,
        @Param("startDate") Instant startDate,
        @Param("endDate") Instant endDate
    );

    // Posts attributed to ALL of the given entities.
    @Query(value = "SELECT m.* FROM mentions_all m WHERE ( " +
           "  SELECT COUNT(DISTINCT me.managed_entity_id) FROM mention_entities_all me " +
           "  WHERE me.mention_id = m.id AND me.managed_entity_id IN (:entityIds) " +
           ") = :count", nativeQuery = true)
    List<MentionRecord> findIntersectionOfMentions(@Param("entityIds") List<Long> entityIds, @Param("count") int count);

    @Query(value = "SELECT DISTINCT m.* FROM mentions_all m " +
            "JOIN mention_entities_all me ON me.mention_id = m.id " +
            "WHERE me.managed_entity_id IN (:entityIds)",
            nativeQuery = true)
    List<MentionRecord> findUnionOfMentions(@Param("entityIds") List<Long> entityIds);
}
