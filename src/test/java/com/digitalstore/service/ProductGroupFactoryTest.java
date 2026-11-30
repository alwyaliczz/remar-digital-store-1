
package com.digitalstore.service;

import com.digitalstore.service.ProductGroupFactory.Group;
import com.digitalstore.service.ProductGroupFactory.Tariff;
import com.digitalstore.service.YandexXlsxParser.YandexProduct;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ProductGroupFactoryTest {

    private static final String IMAGE = "https://cdn.example.com/1.jpg";

    private static final String OTHER_IMAGE =
            "https://cdn.example.com/2.jpg";

    @Test
    void collectsLicenseVariantsIntoOneCard() {

        List<YandexProduct> rows = List.of(
                imazing(
                        "iMazing бессрочный ключ активации официальный "
                                + "5 устройств (активация бессрочной "
                                + "официальной лицензии)",
                        "1"
                ),
                imazing(
                        "iMazing ключ активации официальный "
                                + "1 год Family (семейная) на 20 устройств "
                                + "(активация официальной лицензии)",
                        "11990"
                ),
                imazing(
                        "iMazing ключ активации официальный "
                                + "1 год на 5 устройств "
                                + "(активация официальной лицензии)",
                        "6690"
                ),
                imazing(
                        "iMazing бессрочный ключ активации официальный "
                                + "3 устройства (активация бессрочной "
                                + "официальной лицензии)",
                        "1"
                ),
                imazing(
                        "iMazing ключ активации официальный "
                                + "для вашего устройства "
                                + "(активация официальной лицензии)",
                        "50"
                ),
                imazing(
                        "iMazing ключ активации официальный "
                                + "1 год = 1 устройство "
                                + "(активация официальной лицензии)",
                        "4590"
                )
        );

        List<Group> groups = ProductGroupFactory.group(rows);

        assertThat(groups).hasSize(1);

        Group group = groups.get(0);

        assertThat(group.name())
                .isEqualTo("iMazing ключ активации");

        assertThat(group.tariffs())
                .extracting(Tariff::name)
                .containsExactly(
                        "Бессрочный 5 устройств",
                        "1 год Family на 20 устройств",
                        "1 год на 5 устройств",
                        "Бессрочный 3 устройства",
                        "Для вашего устройства",
                        "1 год = 1 устройство"
                );

        assertThat(group.minPrice()).isEqualByComparingTo("1");
    }

    @Test
    void keepsDifferentSetsApart() {

        List<Group> groups = ProductGroupFactory.group(List.of(
                albion("Albion Online Набор новичка Варвар "
                        + "/ Албион Онлайн Варвар", "299"),
                albion("Albion Online Набор новичка Друид "
                        + "/ Албион Онлайн Друид", "299"),
                albion("Albion Online Набор новичка Охотник "
                        + "/ Албион Онлайн Охотник", "299")
        ));

        assertThat(groups).hasSize(3);

        assertThat(groups)
                .extracting(Group::name)
                .containsExactly(
                        "Albion Online Набор новичка Варвар "
                                + "/ Албион Онлайн Варвар",
                        "Albion Online Набор новичка Друид "
                                + "/ Албион Онлайн Друид",
                        "Albion Online Набор новичка Охотник "
                                + "/ Албион Онлайн Охотник"
                );

        assertThat(groups)
                .allSatisfy(group -> assertThat(group.tariffs())
                        .extracting(Tariff::name)
                        .containsExactly(
                                ProductGroupFactory.DEFAULT_TARIFF_NAME
                        ));
    }

    @Test
    void groupsGoldPacksByAmount() {

        List<Group> groups = ProductGroupFactory.group(List.of(
                albion("Albion Online Золото "
                        + "/ Албион Онлайн Золото — 1700 золота", "289"),
                albion("Albion Online Золото "
                        + "/ Албион Онлайн Золото — 19000 золота", "2890"),
                albion("Albion Online Золото "
                        + "/ Албион Онлайн Золото — 1000 золота", "179")
        ));

        assertThat(groups).hasSize(1);

        Group group = groups.get(0);

        assertThat(group.name()).isEqualTo(
                "Albion Online Золото / Албион Онлайн Золото"
        );

        assertThat(group.tariffs())
                .extracting(Tariff::name)
                .containsExactly(
                        "1700 золота",
                        "19000 золота",
                        "1000 золота"
                );

        assertThat(group.minPrice()).isEqualByComparingTo("179");
    }

    /**
     * Уровни одного сервиса попадают в одну карточку, даже если
     * в названиях нет слова «Подписка»: продавец пишет и «Chat GPT
     * Plus», и «ChatGPT PLUS».
     */
    @Test
    void mergesLevelsWithoutSubscriptionWord() {

        List<Group> groups = ProductGroupFactory.group(List.of(
                branded("Chat GPT Plus 1 месяц", "OpenAI", "1990"),
                branded("Chat GPT Plus 1 год", "OpenAI", "15990"),
                branded("Chat GPT Pro 1 месяц", "OpenAI", "3990"),
                branded("Chat GPT Pro 1 год", "OpenAI", "29990")
        ));

        assertThat(groups)
                .extracting(Group::name)
                .containsExactly("Chat GPT");

        assertThat(groups.get(0).tariffs())
                .extracting(Tariff::name)
                .containsExactly(
                        "Plus 1 месяц",
                        "Plus 1 год",
                        "Pro 1 месяц",
                        "Pro 1 год"
                );

        assertThat(groups.get(0).tariffs())
                .extracting(Tariff::price)
                .containsExactly(
                        new BigDecimal("1990"),
                        new BigDecimal("15990"),
                        new BigDecimal("3990"),
                        new BigDecimal("29990")
                );
    }

    /**
     * «Подписка ChatGPT Plus» и «ChatGPT PLUS» — один товар, хотя
     * у одного названия есть слово «Подписка», а у другого нет.
     */
    @Test
    void mergesSameServiceWithAndWithoutSubscriptionWord() {

        List<Group> groups = ProductGroupFactory.group(List.of(
                branded("Подписка ChatGPT Plus 1 месяц", "OpenAI", "3990"),
                branded("ChatGPT PLUS 1 месяц подписка или продление",
                        "OpenAI", "2990")
        ));

        assertThat(groups)
                .extracting(Group::name)
                .containsExactly("Подписка ChatGPT");

        assertThat(groups.get(0).tariffs())
                .extracting(Tariff::name)
                .containsExactly(
                        "Plus 1 месяц подписка или продление",
                        "Plus 1 месяц"
                );
    }

    /**
     * Номер за уровнем — квота уровня: «Pro 100», «Pro 200»,
     * «Pro 500» — тарифы одной карточки, а не три карточки.
     */
    @Test
    void keepsLevelQuotaInTariffName() {

        List<Group> groups = ProductGroupFactory.group(List.of(
                branded("Подписка ChatGPT Plus 1 месяц", "OpenAI", "3990"),
                branded("Подписка ChatGPT Pro 100 1 месяц", "OpenAI", "18999"),
                branded("Подписка ChatGPT Pro 200 1 месяц", "OpenAI", "24999"),
                branded("Подписка ChatGPT Pro 500 1 месяц", "OpenAI", "77999")
        ));

        assertThat(groups)
                .extracting(Group::name)
                .containsExactly("Подписка ChatGPT");

        assertThat(groups.get(0).tariffs())
                .extracting(Tariff::name)
                .containsExactly(
                        "Plus 1 месяц",
                        "Pro 100 1 месяц",
                        "Pro 200 1 месяц",
                        "Pro 500 1 месяц"
                );
    }

    /**
     * Тарифная сетка Higgsfield Ai: Starter, Creator, Plus, Team,
     * Ultra, Ultimate — один сервис и одна карточка.
     */
    @Test
    void mergesAllTiersOfOneService() {

        List<Group> groups = ProductGroupFactory.group(List.of(
                branded("Higgsfield Ai Starter", "Higgsfield", "990"),
                branded("Higgsfield Ai Creator", "Higgsfield", "1990"),
                branded("Higgsfield Ai Plus", "Higgsfield", "3490"),
                branded("Higgsfield Ai Team", "Higgsfield", "6990"),
                branded("Higgsfield Ai Ultra", "Higgsfield", "12990"),
                branded("Higgsfield Ai Ultimate", "Higgsfield", "24990")
        ));

        assertThat(groups)
                .extracting(Group::name)
                .containsExactly("Higgsfield Ai");

        assertThat(groups.get(0).tariffs())
                .extracting(Tariff::name)
                .containsExactly(
                        "Starter",
                        "Creator",
                        "Plus",
                        "Team",
                        "Ultra",
                        "Ultimate"
                );
    }

    @Test
    void groupsSubscriptionPeriods() {

        List<Group> groups = ProductGroupFactory.group(List.of(
                subscription("Подписка ChatGPT Plus 1 месяц", "1990"),
                subscription("Подписка ChatGPT Plus 12 месяцев", "19900")
        ));

        assertThat(groups).hasSize(1);

        assertThat(groups.get(0).tariffs())
                .extracting(Tariff::name)
                .containsExactly("1 месяц", "12 месяцев");
    }

    @Test
    void mergesDuplicateRowsIntoSingleTariff() {

        List<Group> groups = ProductGroupFactory.group(List.of(
                subscription("Подписка ChatGPT Plus 12 месяцев", "19900"),
                subscription("Подписка ChatGPT Plus 12 месяцев", "19900")
        ));

        assertThat(groups).hasSize(1);

        assertThat(groups.get(0).tariffs()).hasSize(1);
    }


    @Test
    void keepsSameHeadOfDifferentBrandsApart() {

        List<Group> groups = ProductGroupFactory.group(List.of(
                new YandexProduct(
                        "1", "Антивирус 1 год на 3 устройства",
                        List.of(IMAGE), "<p>Описание</p>",
                        "программы", "Kaspersky", new BigDecimal("990")
                ),
                new YandexProduct(
                        "2", "Антивирус 1 год на 3 устройства",
                        List.of(IMAGE), "<p>Описание</p>",
                        "программы", "Dr.Web", new BigDecimal("890")
                )
        ));

        assertThat(groups).hasSize(2);
    }

    @Test
    void withoutGroupingEveryRowIsSeparateCard() {

        List<Group> groups = ProductGroupFactory.eachAsGroup(List.of(
                albion("Albion Online Золото "
                        + "/ Албион Онлайн Золото — 1700 золота", "289"),
                albion("Albion Online Золото "
                        + "/ Албион Онлайн Золото — 19000 золота", "2890")
        ));

        assertThat(groups).hasSize(2);

        assertThat(groups)
                .allSatisfy(group -> assertThat(group.tariffs())
                        .extracting(Tariff::name)
                        .containsExactly(
                                ProductGroupFactory.DEFAULT_TARIFF_NAME
                        ));
    }

    @Test
    void prefersRowWithMoreImagesAsBase() {

        YandexProduct withoutImages = new YandexProduct(
                "1", "Steam пополнение 500 рублей",
                List.of(), "<p>Коротко</p>",
                "игры", "Steam", new BigDecimal("500")
        );

        YandexProduct withImages = new YandexProduct(
                "2", "Steam пополнение 1000 рублей",
                List.of(IMAGE, IMAGE), "<p>Подробное описание</p>",
                "игры", "Steam", new BigDecimal("1000")
        );

        Group group = ProductGroupFactory.group(
                List.of(withoutImages, withImages)
        ).get(0);

        assertThat(group.name()).isEqualTo("Steam пополнение");
        assertThat(group.base()).isSameAs(withImages);
        assertThat(group.tariffs())
                .extracting(Tariff::name)
                .containsExactly("500 рублей", "1000 рублей");
    }

    @Test
    void keepsPipeSeparatedPartsOutOfCardName() {

        List<Group> groups = ProductGroupFactory.group(List.of(
                subscription("Подписка GearUp Solo | 1 месяц "
                        + "| Официальная активация | ГеарАп Соло", "3190"),
                subscription("Подписка GearUp Solo | 3 месяца "
                        + "| Официальная активация | ГеарАп Соло", "5690")
        ));

        assertThat(groups).hasSize(1);

        Group group = groups.get(0);

        assertThat(group.name()).isEqualTo("Подписка GearUp Solo");

        assertThat(group.tariffs())
                .extracting(Tariff::name)
                .containsExactly(
                        "1 месяц",
                        "3 месяца"
                );
    }

    @Test
    void groupsCrystalPacksButNotNewspaperOfSameGame() {

        List<Group> groups = ProductGroupFactory.group(List.of(
                game("AFK Journey | Пополнение 280+14 Кристаллов "
                        + "| Официально | АФК Джорни", "3490"),
                game("AFK Journey | Пополнение 560+28 Кристаллов "
                        + "| Официально | АФК Джорни", "4890"),
                game("AFK Journey Ежемесячник Эсперии: "
                        + "Классическая газета | Esperia Monthly: "
                        + "The Classic Newspaper | Официальная активация",
                        "2390")
        ));

        assertThat(groups).hasSize(2);

        Group crystals = groups.get(0);

        assertThat(crystals.name()).isEqualTo("AFK Journey Пополнение");

        assertThat(crystals.tariffs())
                .extracting(Tariff::name)
                .containsExactly(
                        "280+14 Кристаллов",
                        "560+28 Кристаллов"
                );

        assertThat(groups.get(1).name()).startsWith("AFK Journey Ежемесячник");
    }

    /**
     * Один сервис с уровнями — одна карточка, даже если у строк
     * разный бренд («Seedance Dreamina» и «Dreamina»).
     */
    @Test
    void mergesSameCardWhenBrandIsWrittenDifferently() {

        List<Group> groups = ProductGroupFactory.group(List.of(
                branded("Seedance Dreamina | Basic | 3 месяца "
                        + "| Официальная подписка | Сииденс",
                        "Seedance Dreamina", "5090"),
                branded("Seedance Dreamina | Basic | 1 месяц "
                        + "| Официальная подписка | Сииденс",
                        "Dreamina", "4070"),
                branded("Seedance Dreamina | Advanced | 3 месяца "
                        + "| Официальная подписка | Сииденс",
                        "Seedance Dreamina", "12990")
        ));

        assertThat(groups)
                .extracting(Group::name)
                .containsExactly("Seedance Dreamina");

        assertThat(groups.get(0).tariffs())
                .extracting(Tariff::name)
                .containsExactly(
                        "Basic 1 месяц",
                        "Basic 3 месяца",
                        "Advanced 3 месяца"
                );
    }

    @Test
    void treatsBezBrendaAsNoBrand() {

        List<Group> groups = ProductGroupFactory.group(List.of(
                branded("Подписка Airlearn Pro 1 год - "
                        + "официальная подписка эйрлерн про 1 год",
                        "Нет бренда", "4999"),
                branded("Подписка Airlearn Pro 6 месяцев - "
                        + "официальная подписка эйрлерн про 6 месяцев",
                        "Нет бренда", "3999"),
                branded("Подписка Airlearn Pro (семейная) 1 год - "
                        + "официальная подписка эйрлерн про семейная 1 год",
                        "Без бренда", "6999")
        ));

        assertThat(groups).hasSize(1);

        assertThat(groups.get(0).name())
                .isEqualTo("Подписка Airlearn Pro");
    }

    @Test
    void keepsBrandlessCardApartFromBrandedOne() {

        List<Group> groups = ProductGroupFactory.group(List.of(
                branded("Антивирус 1 год на 3 устройства",
                        "Нет бренда", "990"),
                branded("Антивирус 1 год на 3 устройства",
                        "Kaspersky", "1290")
        ));

        assertThat(groups).hasSize(2);
    }

    @Test
    void splitsKlingIntoTopUpAndSubscriptions() {

        List<Group> groups = ProductGroupFactory.group(List.of(
                branded("Пополнение Kling Ai 3300+200 кредитов "
                        + "| Официальная активация | Клинг Аи",
                        "Kling Ai", "990"),
                branded("Пополнение Kling Ai 1200 кредитов "
                        + "| Официальная активация | Клинг Аи",
                        "Kling Ai", "490"),
                branded("Подписка Kling Ai Standard 1 месяц "
                        + "(первая активация) "
                        + "| Официальная подписка | Клинг Аи",
                        "Kling Ai", "1490"),
                branded("Подписка Kling Ai Pro 3 месяца "
                        + "| Официальная подписка | Клинг Аи",
                        "Kling Ai", "7990"),
                branded("Подписка Kling Ai Premier 1 месяц "
                        + "| Официальная подписка | Клинг Аи",
                        "Kling Ai", "5990"),
                branded("Подписка Kling Ai Pro 1 месяц "
                        + "| Официальная подписка | Клинг Аи",
                        "Kling Ai", "2990")
        ));

        assertThat(groups)
                .extracting(Group::name)
                .containsExactly(
                        "Пополнение Kling Ai",
                        "Подписка Kling Ai"
                );

        assertThat(groups.get(0).tariffs())
                .extracting(Tariff::name)
                .containsExactly(
                        "3300+200 кредитов",
                        "1200 кредитов"
                );

        // Уровни склеенной карточки идут от младшего к старшему,
        // скобки с условием тарифа остаются.
        assertThat(groups.get(1).tariffs())
                .extracting(Tariff::name)
                .containsExactly(
                        "Standard 1 месяц (первая активация)",
                        "Pro 1 месяц",
                        "Pro 3 месяца",
                        "Premier 1 месяц"
                );
    }

    /**
     * Тарифная сетка продавца может называть уровни «basic», «Pro»,
     * «Vip», «Eilte» (опечатка вместо «Elite»), «Ultra Eilte».
     * Это один и тот же сервис, поэтому карточка должна быть одна,
     * а уровни — в названиях тарифов от младшего к старшему.
     */
    @Test
    void mergesVipAndEliteLevelsOfOneService() {

        String category = "досуг и развлечения / онлайн-подписки "
                + "и карты оплаты / игровая валюта";

        List<Group> groups = ProductGroupFactory.group(List.of(
                syntx("Подписка Syntx AI basic (260 токенов) 1 месяц - "
                        + "официальная подписка синткс бейсик 1 месяц",
                        "2999", category),
                syntx("Подписка Syntx AI basic (3120 токенов) 1 год - "
                        + "официальная подписка синткс бейсик 1 год",
                        "19999", category),
                syntx("Подписка Syntx AI Pro (680 токенов) 1 месяц - "
                        + "официальная подписка синткс про 1 месяц",
                        "4499", category),
                syntx("Подписка Syntx AI Eilte (2600 токенов) 1 месяц - "
                        + "официальная подписка синткс элит 1 месяц",
                        "12999", category),
                syntx("Подписка Syntx AI Vip (1700 токенов) 1 месяц - "
                        + "официальная подписка синткс вип 1 месяц",
                        "9999", category),
                syntx("Подписка Syntx AI Ultra Eilte (3000 токенов) "
                        + "1 месяц - официальная подписка синткс "
                        + "ультра элит 1 месяц",
                        "22999", category)
        ));

        assertThat(groups)
                .extracting(Group::name)
                .containsExactly("Подписка Syntx AI");

        assertThat(groups.get(0).tariffs())
                .extracting(Tariff::name)
                .containsExactly(
                        "Basic 1 месяц",
                        "Basic 1 год",
                        "Pro 1 месяц",
                        "VIP 1 месяц",
                        "Elite 1 месяц",
                        "Ultra Elite 1 месяц"
                );

        assertThat(groups.get(0).tariffs())
                .extracting(Tariff::price)
                .containsExactly(
                        new BigDecimal("2999"),
                        new BigDecimal("19999"),
                        new BigDecimal("4499"),
                        new BigDecimal("9999"),
                        new BigDecimal("12999"),
                        new BigDecimal("22999")
                );
    }

    @Test
    void trimsSellerAppendixButKeepsKeyActivation() {

        List<Group> groups = ProductGroupFactory.group(List.of(
                branded("ABBYY FineReader PDF 16 Standard "
                        + "ключ официальный", "ABBYY", "3990"),
                branded("iMazing ключ активации официальный",
                        "iMazing", "4590")
        ));

        assertThat(groups)
                .extracting(Group::name)
                .containsExactly(
                        "ABBYY FineReader PDF 16 Standard ключ",
                        "iMazing ключ активации"
                );
    }

    @Test
    void keepsCyrillicAliasOfBrand() {

        List<Group> groups = ProductGroupFactory.group(List.of(
                albion("Albion Online Золото "
                        + "/ Албион Онлайн Золото — 1700 золота", "289")
        ));

        assertThat(groups.get(0).name())
                .isEqualTo("Albion Online Золото / Албион Онлайн Золото");
    }

    @Test
    void mergesImagesOfAllRows() {

        Group group = ProductGroupFactory.group(List.of(
                new YandexProduct(
                        "1", "Steam пополнение 500 рублей",
                        List.of(IMAGE), "<p>Коротко</p>",
                        "игры", "Steam", new BigDecimal("500")
                ),
                new YandexProduct(
                        "2", "Steam пополнение 1000 рублей",
                        List.of(OTHER_IMAGE, IMAGE), "<p>Подробно</p>",
                        "игры", "Steam", new BigDecimal("1000")
                )
        )).get(0);

        assertThat(group.base().imageUrls())
                .containsExactly(OTHER_IMAGE, IMAGE);
    }

    private static YandexProduct branded(
            String name,
            String brand,
            String price
    ) {

        return new YandexProduct(
                "sku",
                name,
                List.of(IMAGE),
                "<p>Описание товара</p>",
                "досуг и развлечения / онлайн-подписки и карты оплаты",
                brand,
                new BigDecimal(price)
        );
    }

    private static YandexProduct game(String name, String price) {

        return new YandexProduct(
                "sku",
                name,
                List.of(IMAGE),
                "<p>Описание игрового товара</p>",
                "игры / игровая валюта",
                "Нет бренда",
                new BigDecimal(price)
        );
    }

    private static YandexProduct imazing(String name, String price) {

        return new YandexProduct(
                "sku",
                name,
                List.of(IMAGE),
                "<p>Описание лицензии</p>",
                "услуги и развлечения / онлайн-подписки",
                "iMazing",
                new BigDecimal(price)
        );
    }

    private static YandexProduct albion(String name, String price) {

        return new YandexProduct(
                "sku",
                name,
                List.of(IMAGE),
                "<p>Описание товара</p>",
                "игры / игровая валюта",
                "Нет бренда",
                new BigDecimal(price)
        );
    }

    private static YandexProduct syntx(
            String name,
            String price,
            String category
    ) {

        return new YandexProduct(
                "sku",
                name,
                List.of(IMAGE),
                "<p>Описание подписки</p>",
                category,
                "SYNTX AI",
                new BigDecimal(price)
        );
    }

    private static YandexProduct subscription(String name, String price) {

        return new YandexProduct(
                "sku",
                name,
                List.of(IMAGE),
                "<p>Описание подписки</p>",
                "услуги и развлечения / онлайн-подписки",
                "Нет бренда",
                new BigDecimal(price)
        );
    }
}
