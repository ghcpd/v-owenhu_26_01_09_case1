package com.example.orderservice.repository;

import com.example.orderservice.model.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface OrderRepository extends JpaRepository<Order, String> {
    
    List<Order> findByUserId(Long userId);
    
    List<Order> findByStatus(String status);
    
    @Query(value = "SELECT * FROM orders WHERE jsonb_extract_path_text(metadata::jsonb, 'category') = :category", 
           nativeQuery = true)
    List<Order> findByMetadataCategory(@Param("category") String category);
    
    @Query(value = "SELECT * FROM orders WHERE jsonb_extract_path_text(metadata::jsonb, 'priority') = :priority AND status = :status", 
           nativeQuery = true)
    List<Order> findByMetadataPriorityAndStatus(@Param("priority") String priority, @Param("status") String status);
}
