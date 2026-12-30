package com.capsule.repository;

import com.capsule.domain.OcrResult;
import com.capsule.domain.OcrSubjectType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface OcrResultRepository extends JpaRepository<OcrResult, UUID> {

    Optional<OcrResult> findTopBySubjectTypeAndSubjectIdOrderByCreatedAtDesc(
            OcrSubjectType subjectType, UUID subjectId);
}
