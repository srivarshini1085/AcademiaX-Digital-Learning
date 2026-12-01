package com.academiax.payment.repository;

import com.academiax.payment.config.JpaAuditingConfiguration;
import com.academiax.payment.entity.Payment;
import com.academiax.payment.entity.PaymentStatus;
import com.academiax.payment.entity.Refund;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:payment_relationships;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@ActiveProfiles("test")
@Import(JpaAuditingConfiguration.class)
class RefundRelationshipRepositoryTest {
    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private RefundRepository refundRepository;

    @Test
    void persistsRefundWithPaymentAndCalculatesSuccessfulRevenue() {
        Payment payment = Payment.builder()
                .enrollmentId(5L)
                .studentId(6L)
                .amount(BigDecimal.valueOf(125))
                .status(PaymentStatus.SUCCESS)
                .transactionRef("TXN-TEST-1")
                .refunds(new java.util.ArrayList<>())
                .build();
        Refund refund = Refund.builder()
                .payment(payment)
                .amount(BigDecimal.valueOf(25))
                .reason("Partial refund")
                .refundReference("REF-TEST-1")
                .build();
        payment.getRefunds().add(refund);
        payment = paymentRepository.saveAndFlush(payment);

        assertThat(paymentRepository.findDetailsById(payment.getId()).orElseThrow().getRefunds())
                .extracting(Refund::getRefundReference)
                .containsExactly("REF-TEST-1");
        assertThat(refundRepository.findByPaymentId(payment.getId(), org.springframework.data.domain.PageRequest.of(0, 10))
                .getContent()).hasSize(1);
        assertThat(paymentRepository.calculateTotalRevenue()).isEqualByComparingTo("125");
    }
}
