
package com.digitalstore.service;

import com.digitalstore.service.YandexXlsxParser.YandexProduct;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Правила, по которым строки выгрузки Маркета попадают в каталог.
 *
 * <p>Продавец держит в выгрузке и служебные строки: пробные тарифы
 * на день за 50 ₽, ключи за 1 ₽. Такие товары не переносятся:
 * в каталоге они дают карточки с ценой, которая не покрывает
 * комиссию и доставку кода.</p>
 */
public final class ImportPolicy {

    /**
     * Нижняя граница цены: товары за 50 ₽ и дешевле не импортируются.
     */
    public static final BigDecimal MIN_PRICE = new BigDecimal("50");

    private ImportPolicy() {
    }

    /**
     * Строки, которые нужно импортировать: цена выше
     * {@link #MIN_PRICE}.
     */
    public static List<YandexProduct> importable(
            List<YandexProduct> rows
    ) {

        List<YandexProduct> result = new ArrayList<>();

        if (rows == null) {
            return result;
        }

        for (YandexProduct row : rows) {

            if (isImportable(row)) {
                result.add(row);
            }
        }

        return result;
    }

    /**
     * Импортируется ли строка: у неё есть цена и она выше
     * {@link #MIN_PRICE}.
     */
    public static boolean isImportable(YandexProduct row) {

        return row != null
                && row.price() != null
                && row.price().compareTo(MIN_PRICE) > 0;
    }
}
