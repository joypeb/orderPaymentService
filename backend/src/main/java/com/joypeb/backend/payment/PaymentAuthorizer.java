package com.joypeb.backend.payment;

import org.springframework.stereotype.Component;

interface PaymentAuthorizer {
    boolean authorize(Payment payment);
}

@Component
class MockPaymentAuthorizer implements PaymentAuthorizer {
    @Override
    public boolean authorize(Payment payment) {
        return true;
    }
}
