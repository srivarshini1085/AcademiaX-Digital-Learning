package com.academiax.payment.repository;

import com.academiax.payment.entity.Refund;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface RefundRepository extends JpaRepository<Refund, Long> {
    List<Refund> findByPaymentIdOrderByCreatedAtAsc(Long paymentId);
    Page<Refund> findByPaymentId(Long paymentId, Pageable pageable);
}
