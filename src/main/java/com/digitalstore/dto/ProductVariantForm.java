
package com.digitalstore.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class ProductVariantForm {

    @NotBlank(message = "Введите название тарифа")
    @Size(
            max = 100,
            message = "Название не должно превышать 100 символов"
    )
    private String name;

    @NotNull(message = "Укажите стоимость тарифа")
    @DecimalMin(
            value = "0.01",
            message = "Стоимость должна быть больше нуля"
    )
    @Digits(
            integer = 10,
            fraction = 2,
            message = "Некорректный формат стоимости"
    )
    private BigDecimal price;

    private Boolean active = true;
}
