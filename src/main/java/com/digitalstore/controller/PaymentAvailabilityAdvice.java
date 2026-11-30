
package com.digitalstore.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class PaymentAvailabilityAdvice {

    private final boolean paymentEnabled;

    public PaymentAvailabilityAdvice(
            @Value("${payanyway.enabled:false}")
            boolean paymentEnabled
    ) {
        this.paymentEnabled = paymentEnabled;
    }

    @ModelAttribute("paymentEnabled")
    public boolean paymentEnabled() {
        return paymentEnabled;
    }
}
