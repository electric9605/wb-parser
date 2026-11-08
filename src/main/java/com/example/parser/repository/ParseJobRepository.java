package com.example.parser.repository;

import com.example.parser.model.ParseJob;
import com.example.parser.model.ParseStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ParseJobRepository extends JpaRepository<ParseJob, Long> {

    List<ParseJob> findByStatus(ParseStatus status);

    List<ParseJob> findByProductId(String productId);
}