
package com.digitalstore.service;

import com.digitalstore.service.YandexXlsxParser.YandexProduct;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Склейка строк выгрузки Маркета в одну карточку с тарифами.
 *
 * <p>Один и тот же товар занимает в выгрузке несколько строк,
 * которые отличаются только условиями лицензии:</p>
 *
 * <pre>
 * iMazing ключ активации официальный 1 год на 5 устройств
 * iMazing ключ активации официальный 1 год Family на 20 устройств
 * iMazing бессрочный ключ активации официальный 5 устройств
 * </pre>
 *
 * <p>Название делится на «голову» — общую часть, она становится
 * названием карточки, — и «хвост» с условиями, он становится
 * названием тарифа. Строки с одинаковой головой собираются
 * в одну карточку. Если различий в названии нет, карточка
 * получает один тариф «Стандарт».</p>
 *
 * <p>Чтобы разные товары не склеились случайно, ключ группировки
 * включает категорию Маркета и бренд: «Золото» для двух разных игр
 * остаётся двумя карточками. Бренд в выгрузке заполняют вручную,
 * поэтому одинаковые названия склеиваются и тогда, когда бренд указан
 * по-разному: «Нет бренда» и «Без бренда», «Dreamina» и
 * «Seedance Dreamina» — один и тот же товар.</p>
 */
public final class ProductGroupFactory {

    /**
     * Тариф карточки без выраженных условий
     * (например, игровой набор целиком).
     */
    public static final String DEFAULT_TARIFF_NAME = "Стандарт";

    private static final int TARIFF_NAME_LENGTH = 100;

    /**
     * Предел фото на карточку. В выгрузке у каждой строки может быть
     * до 30 фото, но у карточки с десятком тарифов такие галереи
     * склеились бы в сотни файлов.
     */
    private static final int MAX_IMAGES = 30;

    private static final Pattern PARENTHESES = Pattern.compile(
            "\\(([^)]*)\\)"
    );

    /**
     * Скобки, которые важны для тарифа: «(первая активация)»,
     * «(бонус)», «(скидка)». Остальные скобки — служебные
     * пояснения продавца («(активация официальной лицензии)») —
     * из названия убираются.
     */
    private static final List<String> KEPT_PARENTHESES = List.of(
            "перв", "бонус", "скидк", "пробн", "подар", "акци",
            "trial", "first", "bonus", "gift", "promo"
    );

    /**
     * Приписки продавца в конце условий: «… - официальная активация
     * подписки клинг аэй любой аккаунт». Условий тарифа они
     * не содержат, поэтому в названии тарифа не нужны.
     */
    private static final List<String> SELLER_TAIL_MARKERS = List.of(
            "официальн", "активац", "быстр", "моментальн", "гарант",
            "поддержк", "любой аккаунт", "очер", "инструкц",
            "дополнительн", "по запросу", "24/7"
    );

    /**
     * Приписки продавца только в составном виде: «онлайн-активация»,
     * «online-key». Само слово «Онлайн» — часть названий вроде
     * «Албион Онлайн», поэтому припиской не считается.
     */
    private static final List<String> SELLER_COMPOUND_MARKERS = List.of(
            "онлайн-", "online-"
    );

    /**
     * Разделитель условий внутри хвоста названия:
     * «1 месяц - 3000 кредитов - официальная активация».
     */
    private static final Pattern TAIL_SEPARATOR = Pattern.compile(
            "\\s+[-—–]\\s+"
    );

    /**
     * Уровни подписки одного сервиса: «Подписка Kling Ai Pro»,
     * «Подписка Kling Ai Standard», «Подписка Kling Ai Premier» —
     * это варианты одной карточки, а не разные товары.
     *
     * <p>Список пополняется по мере появления новых тарифных сеток:
     * «Vip», «Elite», «Gold» у разных сервисов значат одно и то же —
     * старшинство подписки, поэтому без них «Подписка Syntx AI basic»
     * и «Подписка Syntx AI Vip» оставались разными карточками.</p>
     */
    private static final Set<String> SUBSCRIPTION_LEVELS = Set.of(
            "pro", "prof", "premium", "premier", "standard", "basic",
            "base", "lite", "light", "plus", "ultra", "max", "team",
            "business", "enterprise", "start", "starter", "advanced",
            "expert", "master", "personal", "student", "edu",
            "vip", "elite", "eilte", "gold", "silver", "platinum",
            "go", "creator", "ultimate",
            "вип", "элит", "ультра"
    );

    /**
     * Как уровень подписки пишется в названии тарифа. Здесь же
     * чинятся опечатки продавца: «Eilte» → «Elite», «Vip» → «VIP».
     * Ключи — в нормализованном виде ({@link #bare(String)}).
     */
    private static final Map<String, String> LEVEL_NAMES = Map.ofEntries(
            Map.entry("student", "Student"),
            Map.entry("edu", "Edu"),
            Map.entry("personal", "Personal"),
            Map.entry("basic", "Basic"),
            Map.entry("base", "Base"),
            Map.entry("start", "Start"),
            Map.entry("starter", "Starter"),
            Map.entry("lite", "Lite"),
            Map.entry("light", "Light"),
            Map.entry("standard", "Standard"),
            Map.entry("plus", "Plus"),
            Map.entry("advanced", "Advanced"),
            Map.entry("expert", "Expert"),
            Map.entry("pro", "Pro"),
            Map.entry("prof", "Prof"),
            Map.entry("premium", "Premium"),
            Map.entry("premier", "Premier"),
            Map.entry("master", "Master"),
            Map.entry("gold", "Gold"),
            Map.entry("silver", "Silver"),
            Map.entry("platinum", "Platinum"),
            Map.entry("vip", "VIP"),
            Map.entry("вип", "VIP"),
            Map.entry("elite", "Elite"),
            Map.entry("eilte", "Elite"),
            Map.entry("элит", "Elite"),
            Map.entry("ultra", "Ultra"),
            Map.entry("ультра", "Ultra"),
            Map.entry("max", "Max"),
            Map.entry("team", "Team"),
            Map.entry("business", "Business"),
            Map.entry("enterprise", "Enterprise"),
            Map.entry("go", "Go"),
            Map.entry("creator", "Creator"),
            Map.entry("ultimate", "Ultimate")
    );

    /**
     * Порядок уровней подписки от младшего к старшему: тарифы
     * склеенной карточки идут по возрастанию уровня, а не
     * в порядке строк выгрузки.
     */
    private static final List<String> LEVEL_ORDER = List.of(
            "student", "edu", "personal", "basic", "base", "go", "start",
            "starter", "creator", "lite", "light", "standard", "plus",
            "advanced", "expert", "pro", "prof", "premium", "premier",
            "team", "master", "gold", "silver", "vip", "elite",
            "platinum", "ultra", "ultimate", "max", "business", "enterprise"
    );

    /**
     * Слова, с которых начинается название товара определённого
     * типа: «Подписка …», «Пополнение …». Основа карточки,
     * состоящая только из такого слова («Подписка»), не годится:
     * в ней нет названия сервиса.
     */
    private static final List<String> TYPE_WORDS = List.of(
            "подписка", "подписки", "подписку", "пополнение",
            "пополнения", "пополнение подписки"
    );

    /**
     * Слова «подписка» в начале названия: в ключе сервиса они
     * не учитываются, поэтому «Подписка ChatGPT Pro» и «ChatGPT
     * Plus» попадают в одну карточку.
     *
     * <p>«Пополнение» сюда не входит: «Пополнение Kling Ai Pro» —
     * другой товар, чем «Подписка Kling Ai Pro».</p>
     */
    private static final List<String> SUBSCRIPTION_WORDS = List.of(
            "подписка", "подписки", "подписку", "подпиской"
    );

    private static final Pattern SPACES = Pattern.compile("\\s+");

    private static final Pattern NUMBER = Pattern.compile(
            "\\d+([.,]\\d+)?(\\+\\d+)?"
    );

    /**
     * Число, слитое с единицей измерения: «1год», «3устройства».
     */
    private static final Pattern NUMBER_WITH_UNIT = Pattern.compile(
            "\\d+(год\\w*|лет|мес\\w*|дн\\w*|шт\\w*|пк|pc"
                    + "|year\\w*|month\\w*|day\\w*|device\\w*|user\\w*)"
    );

    /**
     * Единицы измерения количества: после них начинаются условия
     * лицензии, а не название товара.
     */
    private static final List<String> QUANTITY_UNITS = List.of(
            "год", "года", "году", "лет",
            "месяц", "месяца", "месяцев", "мес",
            "день", "дня", "дней", "дн", "сутки", "суток",
            "устройство", "устройства", "устройств", "устройстве",
            "пк", "pc", "компьютер", "компьютера", "компьютеров",
            "шт", "штука", "штуки", "штук",
            "золота", "золото", "голды", "голда",
            "монет", "монеты", "монета",
            "очко", "очка", "очков", "очки",
            "кристалл", "кристалла", "кристаллов", "кристаллы",
            "гем", "гема", "гемов", "гемы",
            "кредит", "кредита", "кредитов", "кредиты",
            "коин", "коина", "коинов", "коины",
            "юнит", "юнита", "юнитов", "юниты",
            "мочи", "mochi",
            "рублей", "рубля", "руб",
            "year", "years", "month", "months", "day", "days",
            "device", "devices", "user", "users",
            "credit", "credits", "coin", "coins",
            "gem", "gems", "token", "tokens",
            "point", "points", "unit", "units"
    );

    /**
     * Слова об условиях лицензии: в названии карточки они лишние,
     * поэтому уходят в название тарифа.
     */
    private static final List<String> LICENSE_WORDS = List.of(
            "family", "семейная", "семейный", "семейное", "семейной",
            "бессрочная", "бессрочный", "бессрочное",
            "бессрочной", "бессрочного",
            "пожизненная", "пожизненный", "пожизненное",
            "навсегда"
    );

    /**
     * Разделители, после которых начинаются условия
     * («Золото — 1700 золота»).
     *
     * <p>Вертикальная черта сюда не входит: в выгрузке она разделяет
     * части названия, а не условия, и по ней разные товары одного
     * бренда склеились бы в одну карточку.</p>
     */
    private static final List<String> SEPARATORS = List.of(
            "—", "–", "-", "=", ":", ";"
    );

    /**
     * Знаки-разделители частей названия: в названии карточки они
     * не нужны, в названии тарифа остаются как есть.
     */
    private static final List<String> GLUE_TOKENS = List.of("|");

    /**
     * Знаки, которые в названии карточки не нужны вовсе:
     * «Подписка Freepik Premium , официальная активация» → без запятой.
     */
    private static final List<String> HEAD_PUNCTUATION = List.of(",", ";");

    /**
     * Слова, после которых «активация» — часть названия товара,
     * а не приписка продавца: «ключ активации».
     */
    private static final List<String> KEY_WORDS = List.of(
            "ключ", "ключа", "ключи", "ключей",
            "код", "кода", "коды", "кодов"
    );

    /**
     * Названия активации: после «ключ» это часть названия товара.
     */
    private static final List<String> ACTIVATION_WORDS = List.of(
            "активац", "activation", "activate"
    );

    /**
     * Знаки, которые могут заканчивать название карточки или
     * тарифа и должны быть срезаны: «Pro 1 месяц |» → «Pro 1
     * месяц». Закрывающая скобка сюда не входит — «(бонус)»
     * остаётся как есть.
     */
    private static final String TRAILING_PUNCTUATION = ",;:—–-|/•*+=";

    /**
     * Служебные слова и знаки, которые не должны заканчивать
     * название карточки: «… официальный на».
     */
    private static final List<String> CONNECTORS = List.of(
            "на", "для", "в", "во", "с", "со", "и", "от", "до", "по",
            "из", "к", "о", "об",
            "/", "|", "—", "–", "-", "=", ":", ";", ",", "•", "*", "+"
    );

    private static final List<String> PREPOSITIONS_BEFORE_QUANTITY =
            List.of("для", "на");

    private ProductGroupFactory() {
    }

    /**
     * Тариф карточки: название условия и цена.
     */
    public record Tariff(String name, BigDecimal price) {
    }

    /**
     * Готовая карточка: название, строка-основа
     * (из неё берутся описание и фото) и тарифы.
     */
    public record Group(
            String name,
            YandexProduct base,
            List<Tariff> tariffs
    ) {

        /**
         * Минимальная цена среди тарифов — для SEO-блока.
         */
        public BigDecimal minPrice() {

            BigDecimal min = null;

            for (Tariff tariff : tariffs) {

                if (tariff.price() == null) {
                    continue;
                }

                if (min == null || tariff.price().compareTo(min) < 0) {
                    min = tariff.price();
                }
            }

            return min;
        }
    }

    private record Row(YandexProduct product, NameParts parts) {
    }

    private record NameParts(String head, String tail) {
    }
    // ==========================================
    // ГРУППИРОВКА
    // ==========================================

    /**
     * Группирует строки выгрузки: строки с одинаковой головой
     * названия (в одной категории и с одним брендом) становятся
     * одной карточкой, отличия — тарифами.
     */
    public static List<Group> group(List<YandexProduct> rows) {

        Map<String, List<Row>> byKey = new LinkedHashMap<>();

        if (rows != null) {

            for (YandexProduct row : rows) {

                if (row == null || row.name() == null
                        || row.name().isBlank()) {
                    continue;
                }

                NameParts parts = split(row.name());

                byKey.computeIfAbsent(
                        key(row, parts),
                        ignored -> new ArrayList<>()
                ).add(new Row(row, parts));
            }
        }

        List<Group> groups = new ArrayList<>();

        for (List<Row> sameProduct : byKey.values()) {
            groups.add(toGroup(sameProduct));
        }

        return mergeLevelCards(mergeSameCards(groups));
    }

    /**
     * Склеивает карточки с одинаковым названием, если бренд в выгрузке
     * указан непоследовательно: «Нет бренда» и «Без бренда»,
     * «Dreamina» и «Seedance Dreamina». Иначе один товар попал бы
     * в каталог двумя карточками с одинаковым названием.
     */
    private static List<Group> mergeSameCards(List<Group> groups) {

        List<Group> merged = new ArrayList<>();

        for (Group group : groups) {

            boolean mergedInto = false;

            for (int index = 0; index < merged.size(); index++) {

                Group candidate = merged.get(index);

                if (!sameCard(candidate, group)) {
                    continue;
                }

                merged.set(index, combine(candidate, group));

                mergedInto = true;

                break;
            }

            if (!mergedInto) {
                merged.add(group);
            }
        }

        return merged;
    }

    private static boolean sameCard(Group first, Group second) {

        return ProductNameKey.of(first.name())
                .equals(ProductNameKey.of(second.name()))
                && relatedBrands(
                        first.base().brand(),
                        second.base().brand()
                );
    }

    /**
     * Бренды считаются одним и тем же, если совпадают полностью или
     * один дополняет другой: «dreamina» ⊂ «seedance dreamina».
     * Бренд, указанный только у одной строки, оставляет карточки
     * разными: «Антивирус» без бренда и «Антивирус» Kaspersky —
     * разные товары.
     */
    private static boolean relatedBrands(String first, String second) {

        Set<String> firstTokens = brandTokens(first);

        Set<String> secondTokens = brandTokens(second);

        if (firstTokens.isEmpty() || secondTokens.isEmpty()) {
            return firstTokens.equals(secondTokens);
        }

        return firstTokens.containsAll(secondTokens)
                || secondTokens.containsAll(firstTokens);
    }

    private static Set<String> brandTokens(String brand) {

        String key = ProductNameKey.of(realBrand(brand));

        if (key.isBlank()) {
            return Set.of();
        }

        return Set.copyOf(List.of(key.split(" ")));
    }

    private static Group combine(Group first, Group second) {

        List<Tariff> tariffs = new ArrayList<>(first.tariffs());

        Map<String, Boolean> used = new HashMap<>();

        for (Tariff tariff : tariffs) {
            used.put(ProductNameKey.of(tariff.name()), Boolean.TRUE);
        }

        for (Tariff tariff : second.tariffs()) {

            if (used.putIfAbsent(
                    ProductNameKey.of(tariff.name()),
                    Boolean.TRUE
            ) != null) {
                continue;
            }

            tariffs.add(tariff);
        }

        return new Group(
                first.name(),
                mergeProduct(first.base(), second.base()),
                List.copyOf(tariffs)
        );
    }

    // ==========================================
    // УРОВНИ ПОДПИСКИ
    // ==========================================

    private record LevelParts(String stem, String level) {
    }

    /**
     * Склеивает карточки одного сервиса, которые отличаются только
     * уровнем подписки: «Подписка Kling Ai Pro», «Подписка Kling Ai
     * Standard» и «Подписка Kling Ai Premier» становятся одной
     * карточкой «Подписка Kling Ai», а уровень входит в название
     * тарифа.
     *
     * <p>Склейка срабатывает, только если у сервиса действительно
     * несколько уровней: «Подписка ChatGPT Plus» без второго уровня
     * остаётся карточкой «Подписка ChatGPT Plus».</p>
     */
    private static List<Group> mergeLevelCards(List<Group> groups) {

        Map<String, List<Group>> byStem = new LinkedHashMap<>();

        for (Group group : groups) {

            LevelParts parts = levelParts(group);

            if (parts == null) {
                continue;
            }

            byStem.computeIfAbsent(
                    stemKey(parts.stem()),
                    ignored -> new ArrayList<>()
            ).add(group);
        }

        Set<Group> merged = Collections.newSetFromMap(
                new IdentityHashMap<>()
        );

        List<Group> result = new ArrayList<>();

        for (Group group : groups) {

            if (merged.contains(group)) {
                continue;
            }

            LevelParts parts = levelParts(group);

            List<Group> siblings = parts == null
                    ? null
                    : byStem.get(stemKey(parts.stem()));

            if (siblings == null || siblings.size() < 2
                    || !sameFamily(siblings)) {
                result.add(group);
                continue;
            }

            result.add(combineLevels(cardName(siblings), siblings));

            merged.addAll(siblings);
        }

        return result;
    }

    /**
     * Уровень подписки в конце названия: «Подписка Kling Ai Pro» →
     * основа «Подписка Kling Ai», уровень «Pro»; «Chat GPT Plus» →
     * «Chat GPT» и «Plus». Слово «Подписка» в начале названия
     * не обязательно: у продавцов встречается и «Chat GPT Plus»,
     * и «Подписка ChatGPT Plus».
     *
     * <p>Номер, стоящий сразу за уровнем, — его квота: «Подписка
     * ChatGPT Pro 100» остаётся уровнем «Pro 100», иначе «Pro 100»,
     * «Pro 200» и «Pro 500» стали бы отдельными карточками.</p>
     */
    private static LevelParts levelParts(Group group) {

        String name = group.name();

        if (name == null || name.isBlank()) {
            return null;
        }

        List<String> tokens = new ArrayList<>(List.of(name.split("\\s+")));

        int end = tokens.size();

        String quota = null;

        if (end > 1
                && isQuota(tokens.get(end - 1))
                && levelName(tokens.get(end - 2)) != null) {

            quota = tokens.get(end - 1);
            end--;
        }

        List<String> levels = new ArrayList<>();

        // Уровень бывает составным: «Подписка Syntx AI Ultra Elite».
        // Снимаем уровни с конца, пока в основе остаётся хоть слово.
        while (end > 1) {

            String level = levelName(tokens.get(end - 1));

            if (level == null) {
                break;
            }

            levels.add(0, level);
            end--;
        }

        if (levels.isEmpty()) {
            return null;
        }

        if (quota != null) {
            levels.add(quota);
        }

        String stem = trimTrailingPunctuation(join(tokens.subList(0, end)));

        return stem.isBlank() || isTypeOnly(stem)
                ? null
                : new LevelParts(stem, String.join(" ", levels));
    }

    /**
     * Номер-квота уровня: «Pro 100».
     */
    private static boolean isQuota(String token) {
        return NUMBER.matcher(bare(token)).matches();
    }

    /**
     * Основа состоит только из типа товара («Подписка») —
     * собирать карточку не из чего.
     */
    private static boolean isTypeOnly(String stem) {

        String key = ProductNameKey.of(stem);

        return TYPE_WORDS.stream().anyMatch(key::equals);
    }

    /**
     * Ключ сервиса: основа без слова «Подписка» в начале. Благодаря
     * этому «Подписка Syntx AI» и «Syntx AI Pro» — один сервис.
     */
    private static String stemKey(String stem) {

        List<String> tokens = new ArrayList<>(
                List.of(ProductNameKey.of(stem).split(" "))
        );

        while (tokens.size() > 1
                && SUBSCRIPTION_WORDS.contains(tokens.get(0))) {
            tokens.remove(0);
        }

        return String.join(" ", tokens);
    }

    /**
     * Название склеенной карточки — самая полная основа:
     * «Подписка ChatGPT» предпочтительнее «ChatGPT».
     */
    private static String cardName(List<Group> groups) {

        String best = groups.get(0).name();
        int bestLength = -1;

        for (Group group : groups) {

            LevelParts parts = levelParts(group);

            if (parts == null) {
                continue;
            }

            int length = ProductNameKey.of(parts.stem()).length();

            if (length > bestLength) {
                best = parts.stem();
                bestLength = length;
            }
        }

        return best;
    }

    /**
     * Название уровня для тарифа: «vip» → «VIP», «eilte» → «Elite».
     * Возвращает {@code null}, если слово уровнем не является, —
     * тогда оно остаётся частью названия карточки.
     */
    private static String levelName(String token) {

        String value = bare(token);

        if (!SUBSCRIPTION_LEVELS.contains(value)) {
            return null;
        }

        String name = LEVEL_NAMES.get(value);

        return name == null ? capitalize(value) : name;
    }

    /**
     * Один и тот же сервис: одна категория Маркета
     * и совместимый бренд.
     */
    private static boolean sameFamily(List<Group> groups) {

        Group first = groups.get(0);

        for (Group group : groups) {

            if (!ProductNameKey.of(first.base().marketCategory())
                    .equals(ProductNameKey
                            .of(group.base().marketCategory()))) {
                return false;
            }

            if (!relatedBrands(
                    first.base().brand(),
                    group.base().brand()
            )) {
                return false;
            }
        }

        return true;
    }

    private static Group combineLevels(String stem, List<Group> groups) {

        YandexProduct base = groups.get(0).base();

        List<Tariff> tariffs = new ArrayList<>();

        Map<String, Boolean> used = new HashMap<>();

        for (Group group : groups) {

            base = mergeProduct(base, group.base());

            LevelParts parts = levelParts(group);

            String prefix = parts == null
                    ? ""
                    : capitalize(parts.level()) + " ";

            for (Tariff tariff : group.tariffs()) {

                String name = DEFAULT_TARIFF_NAME.equals(tariff.name())
                        ? trimTrailingPunctuation(prefix)
                        : prefix + tariff.name();

                if (name == null || name.isBlank()) {
                    name = DEFAULT_TARIFF_NAME;
                }

                if (used.putIfAbsent(
                        ProductNameKey.of(name),
                        Boolean.TRUE
                ) != null) {
                    continue;
                }

                tariffs.add(new Tariff(name, tariff.price()));
            }
        }

        tariffs.sort(Comparator
                .comparingInt((Tariff tariff) -> levelRank(tariff.name()))
                .thenComparing(Tariff::price));

        return new Group(stem, base, List.copyOf(tariffs));
    }

    /**
     * Место уровня подписки в {@link #LEVEL_ORDER}: тарифы
     * без уровня уходят в конец.
     */
    private static int levelRank(String name) {

        if (name == null || name.isBlank()) {
            return LEVEL_ORDER.size();
        }

        String level = bare(name.split("\\s+")[0]);

        int rank = LEVEL_ORDER.indexOf(level);

        return rank < 0 ? LEVEL_ORDER.size() : rank;
    }

    private static String capitalize(String value) {

        if (value == null || value.isEmpty()) {
            return "";
        }

        return Character.toUpperCase(value.charAt(0))
                + value.substring(1);
    }

    /**
     * Режим без склейки: каждая строка — отдельная карточка
     * с одним тарифом «Стандарт».
     */
    public static List<Group> eachAsGroup(List<YandexProduct> rows) {

        List<Group> groups = new ArrayList<>();

        if (rows == null) {
            return groups;
        }

        for (YandexProduct row : rows) {

            if (row == null || row.name() == null
                    || row.name().isBlank()) {
                continue;
            }

            groups.add(new Group(
                    row.name().trim(),
                    row,
                    List.of(new Tariff(DEFAULT_TARIFF_NAME, row.price()))
            ));
        }

        return groups;
    }

    private static Group toGroup(List<Row> rows) {

        Row base = baseRow(rows);

        List<Tariff> tariffs = new ArrayList<>();

        Map<String, Boolean> used = new HashMap<>();

        for (Row row : rows) {

            String name = tariffName(row.parts().tail());

            if (used.putIfAbsent(
                    ProductNameKey.of(name),
                    Boolean.TRUE
            ) != null) {
                // Две строки с одинаковыми условиями — один тариф.
                continue;
            }

            tariffs.add(new Tariff(name, row.product().price()));
        }

        return new Group(
                base.parts().head(),
                mergeImages(rows),
                List.copyOf(tariffs)
        );
    }

    /**
     * Все фото карточки: галереи всех строк одной карточки
     * объединяются, а не берутся у одной «лучшей» строки.
     * В выгрузке продавец раскладывает фото по строкам тарифов,
     * поэтому у iMazing на одной строке 8 фото, а на других —
     * остальные; без объединения часть галереи терялась.
     */
    private static YandexProduct mergeImages(List<Row> rows) {

        YandexProduct base = baseRow(rows).product();

        List<String> images = new ArrayList<>(imageUrls(base));

        for (Row row : rows) {
            images = union(images, imageUrls(row.product()));
        }

        return withImages(base, images);
    }

    private static List<String> imageUrls(YandexProduct product) {

        return product == null || product.imageUrls() == null
                ? List.of()
                : product.imageUrls();
    }

    /**
     * Объединяет две галереи без повторов: один и тот же файл
     * в выгрузке встречается и с http, и с https.
     */
    private static List<String> union(
            List<String> first,
            List<String> second
    ) {

        List<String> result = new ArrayList<>(first);

        Set<String> seen = new HashSet<>();

        for (String url : first) {
            seen.add(imageKey(url));
        }

        for (String url : second) {

            if (url == null || url.isBlank()) {
                continue;
            }

            if (seen.add(imageKey(url))) {
                result.add(url.trim());
            }
        }

        return result;
    }

    private static String imageKey(String url) {

        if (url == null) {
            return "";
        }

        String key = url.trim().toLowerCase(Locale.ROOT);

        int schemeEnd = key.indexOf("://");

        if (schemeEnd > 0) {
            key = key.substring(schemeEnd + 3);
        }

        return key.startsWith("www.") ? key.substring(4) : key;
    }

    private static YandexProduct withImages(
            YandexProduct product,
            List<String> images
    ) {

        List<String> limited = images.size() > MAX_IMAGES
                ? List.copyOf(images.subList(0, MAX_IMAGES))
                : List.copyOf(images);

        if (limited.equals(imageUrls(product))) {
            return product;
        }

        return new YandexProduct(
                product.sku(),
                product.name(),
                limited,
                product.descriptionHtml(),
                product.marketCategory(),
                product.brand(),
                product.price()
        );
    }

    /**
     * Из двух строк одной карточки берётся более полная — с большим
     * числом фото и подробным описанием, — а галереи объединяются.
     */
    private static YandexProduct mergeProduct(
            YandexProduct first,
            YandexProduct second
    ) {

        if (first == null) {
            return second;
        }

        if (second == null) {
            return first;
        }

        YandexProduct base = score(second) > score(first)
                ? second
                : first;

        YandexProduct other = base == second ? first : second;

        // Описание берём из строки, где оно есть: у части строк
        // выгрузки колонка «Описание» пустая.
        if (isBlankHtml(base.descriptionHtml())
                && !isBlankHtml(other.descriptionHtml())) {
            base = withDescription(base, other.descriptionHtml());
        }

        return withImages(
                base,
                union(imageUrls(first), imageUrls(second))
        );
    }

    private static boolean isBlankHtml(String html) {

        return html == null
                || HtmlSanitizer.toPlainText(html).isBlank();
    }

    private static YandexProduct withDescription(
            YandexProduct product,
            String descriptionHtml
    ) {

        return new YandexProduct(
                product.sku(),
                product.name(),
                product.imageUrls(),
                descriptionHtml,
                product.marketCategory(),
                product.brand(),
                product.price()
        );
    }

    /**
     * Основа карточки — строка с наибольшим числом фото,
     * при равенстве — с самым подробным описанием:
     * с карточки берутся галерея и тексты.
     */
    private static Row baseRow(List<Row> rows) {

        Row best = rows.get(0);

        long bestScore = score(best);

        for (Row row : rows) {

            long score = score(row);

            if (score > bestScore) {
                best = row;
                bestScore = score;
            }
        }

        return best;
    }

    private static long score(Row row) {

        return score(row.product());
    }

    /**
     * Вес строки: больше фото — важнее, при равенстве — подробнее
     * описание. С самой «полной» строки берутся галерея и тексты.
     */
    private static long score(YandexProduct product) {

        if (product == null) {
            return 0;
        }

        int images = product.imageUrls() == null
                ? 0
                : product.imageUrls().size();

        int description = HtmlSanitizer
                .toPlainText(product.descriptionHtml())
                .length();

        return images * 100_000L + Math.min(description, 99_999);
    }

    private static String key(YandexProduct row, NameParts parts) {

        return ProductNameKey.of(row.marketCategory())
                + "|" + ProductNameKey.of(realBrand(row.brand()))
                + "|" + ProductNameKey.of(parts.head());
    }

    private static String realBrand(String brand) {

        if (brand == null) {
            return "";
        }

        String value = brand.trim();

        String lower = value.toLowerCase(Locale.ROOT);

        if (value.isEmpty()
                || lower.startsWith("нет бренда")
                || lower.startsWith("без бренда")
                || "no brand".equals(lower)) {
            return "";
        }

        return value;
    }


    // ==========================================
    // НАЗВАНИЕ: ГОЛОВА И ХВОСТ
    // ==========================================

    private static NameParts split(String rawName) {

        String cleaned = keepMeaningfulParentheses(rawName);

        List<String> tokens = new ArrayList<>();

        for (String token : cleaned.split("\\s+")) {

            if (!token.isBlank()) {
                tokens.add(token);
            }
        }

        int cut = cutIndex(tokens);

        List<String> head = new ArrayList<>();
        List<String> tail = new ArrayList<>();

        for (int index = 0; index < tokens.size(); index++) {

            String token = tokens.get(index);

            String lower = bare(token);

            boolean licence = LICENSE_WORDS.contains(lower);

            if (index < cut && !licence) {

                if (!GLUE_TOKENS.contains(token)
                        && !GLUE_TOKENS.contains(lower)
                        && !HEAD_PUNCTUATION.contains(token)) {
                    head.add(token);
                }

            } else {
                tail.add(token);
            }
        }

        trimTrailingConnectors(head);
        trimSellerWords(head);
        trimTrailingConnectors(head);
        trimLeadingSeparators(tail);

        String headText = trimTrailingPunctuation(join(head));

        if (headText.isBlank()) {
            // Название начинается с условий — склеивать нечего.
            return new NameParts(join(tokens), "");
        }

        return new NameParts(headText, join(tail));
    }

    /**
     * Убирает служебные скобки, но оставляет важные для тарифа:
     * «(первая активация)», «(бонус)». Иначе два тарифа одного
     * уровня («Pro 1 месяц - 3000 кредитов» и «… (первая
     * активация)») стали бы одним тарифом с одной ценой.
     */
    private static String keepMeaningfulParentheses(String rawName) {

        Matcher matcher = PARENTHESES.matcher(
                rawName == null ? "" : rawName
        );

        StringBuilder result = new StringBuilder();

        while (matcher.find()) {

            String content = matcher.group(1).toLowerCase(Locale.ROOT);

            boolean keep = KEPT_PARENTHESES.stream()
                    .anyMatch(content::contains);

            matcher.appendReplacement(
                    result,
                    keep
                            ? Matcher.quoteReplacement(matcher.group())
                            : " "
            );
        }

        matcher.appendTail(result);

        return result.toString();
    }

    /**
     * Индекс первого слова условий: количества («5 устройств»,
     * «12 месяцев»), разделителя («Золото — 1700») или оборота
     * «для вашего устройства».
     */
    private static int cutIndex(List<String> tokens) {

        for (int index = 1; index < tokens.size(); index++) {

            String token = tokens.get(index);

            String lower = bare(token);

            if (isQuantityStart(tokens, index)) {
                return index;
            }

            if (isSeparatorToken(token) && index >= 2) {
                return index;
            }

            if (PREPOSITIONS_BEFORE_QUANTITY.contains(lower)
                    && isDeviceTurn(tokens, index + 1)) {
                return index;
            }
        }

        return tokens.size();
    }

    private static boolean isSeparatorToken(String token) {

        String lower = bare(token);

        return lower.isEmpty()
                ? SEPARATORS.contains(token)
                : SEPARATORS.contains(lower);
    }

    private static boolean isConnector(String token) {

        String lower = bare(token);

        if (lower.isEmpty()) {
            return CONNECTORS.contains(token)
                    || GLUE_TOKENS.contains(token);
        }

        return CONNECTORS.contains(lower);
    }

    private static boolean isQuantityStart(
            List<String> tokens,
            int index
    ) {

        String token = bare(tokens.get(index));

        if (NUMBER_WITH_UNIT.matcher(token).matches()) {
            return true;
        }

        if (!NUMBER.matcher(token).matches()) {
            return false;
        }

        String next = nextToken(tokens, index + 1);

        if (next != null && QUANTITY_UNITS.contains(next)) {
            return true;
        }

        // Сумма пакетов: «3300 + 200 кредитов», «6600 + 900 кредитов».
        return hasPlus(tokens, index) && isSumStart(tokens, index);
    }

    /**
     * Стоит ли сразу за числом плюс. {@link #nextToken} перескакивает
     * знаки препинания, поэтому плюс ищется по сырым токенам.
     */
    private static boolean hasPlus(List<String> tokens, int index) {

        for (int cursor = index + 1; cursor < tokens.size(); cursor++) {

            String token = tokens.get(cursor).trim();

            if (token.isEmpty()) {
                continue;
            }

            // «3300+200»: плюс склеен с числом.
            return token.contains("+");
        }

        return false;
    }

    /**
     * Условия начинаются с суммы пакетов: «3300 + 200 кредитов» —
     * первое число идёт перед «+», а единица измерения стоит
     * после последнего.
     */
    private static boolean isSumStart(List<String> tokens, int index) {

        for (int cursor = index + 1; cursor < tokens.size(); cursor++) {

            String token = bare(tokens.get(cursor));

            if (token.isBlank()) {
                continue;
            }

            if (!NUMBER.matcher(token).matches()) {
                return false;
            }

            String unit = nextToken(tokens, cursor + 1);

            return unit != null && QUANTITY_UNITS.contains(unit);
        }

        return false;
    }

    private static boolean isDeviceTurn(
            List<String> tokens,
            int index
    ) {

        String next = nextToken(tokens, index);

        return "вашего".equals(next)
                || "всех".equals(next)
                || "любых".equals(next)
                || "одного".equals(next);
    }

    private static String nextToken(List<String> tokens, int index) {

        for (int cursor = index; cursor < tokens.size(); cursor++) {

            String value = bare(tokens.get(cursor));

            if (value.isBlank() || GLUE_TOKENS.contains(value)) {
                continue;
            }

            // Знаки препинания между количеством и единицей
            // («1 , год») не мешают найти единицу измерения.
            if (value.codePoints().noneMatch(Character::isLetterOrDigit)) {
                continue;
            }

            return value;
        }

        return null;
    }

    /**
     * Токен без знаков по краям: «год,», «(1» и «—» приводятся
     * к сравнимому виду.
     */
    private static String bare(String token) {

        if (token == null) {
            return "";
        }

        int start = 0;
        int end = token.length();

        while (start < end && !Character.isLetterOrDigit(token.charAt(start))) {
            start++;
        }

        while (end > start
                && !Character.isLetterOrDigit(token.charAt(end - 1))) {
            end--;
        }

        return token.substring(start, end).toLowerCase(Locale.ROOT);
    }


    // ==========================================
    // НАЗВАНИЕ ТАРИФА
    // ==========================================

    private static String tariffName(String tail) {

        String value = join(
                List.of(trimSellerTail(tail).split(" "))
        );

        if (value.isBlank()) {
            return DEFAULT_TARIFF_NAME;
        }

        String name = Character.toUpperCase(value.charAt(0))
                + value.substring(1);

        if (name.length() <= TARIFF_NAME_LENGTH) {
            return name;
        }

        return name.substring(0, TARIFF_NAME_LENGTH - 1).trim() + "…";
    }

    /**
     * Отрезает от условий приписки продавца: «1 месяц - 3000
     * кредитов - официальная активация подписки клинг аэй любой
     * аккаунт» → «1 месяц - 3000 кредитов».
     */
    private static String trimSellerTail(String tail) {

        String value = tail == null ? "" : tail.trim();

        if (value.isEmpty()) {
            return value;
        }

        List<String> parts = new ArrayList<>(
                List.of(TAIL_SEPARATOR.split(value))
        );

        List<String> kept = new ArrayList<>();

        for (String part : parts) {

            // Приписка выпадает, если до неё остаётся хоть одна
            // часть условий: «Обновление версии - Официальная
            // лицензия - Кубасе» → «Обновление версии - Кубасе».
            if (!kept.isEmpty() && isSellerTail(part)) {
                continue;
            }

            kept.add(part);
        }

        return cutAtSellerWords(String.join(" - ", kept));
    }

    /**
     * Отрезает приписку, которая идёт сразу за условиями, без
     * разделителя: «Personal 1 год активация официальной подписки
     * вордпресс» → «Personal 1 год». Режется только после числа,
     * чтобы название тарифа не осталось пустым.
     */
    private static String cutAtSellerWords(String value) {

        String[] tokens = value.split("\\s+");

        boolean[] protectedTokens = parenthesised(tokens);

        boolean condition = false;

        for (int index = 0; index < tokens.length; index++) {

            String token = bare(tokens[index]);

            if (condition
                    && !protectedTokens[index]
                    && isSellerTail(token)
                    && !isKeyWordBefore(tokens, index)) {

                return trimTrailingPunctuation(
                        String.join(" ", List.of(tokens).subList(0, index))
                );
            }

            if (isConditionWord(tokens[index])) {
                condition = true;
            }
        }

        return value;
    }

    /**
     * Слово называет условие тарифа: срок, количество или уровень
     * подписки. После него приписка продавца уже не нужна.
     */
    private static boolean isConditionWord(String token) {

        String value = bare(token);

        return token.codePoints().anyMatch(Character::isDigit)
                || SUBSCRIPTION_LEVELS.contains(value)
                || LICENSE_WORDS.contains(value);
    }

    /**
     * Токены внутри скобок: «(первая активация)», «(бонус)» —
     * это условия тарифа, и слова продавца в них не ищем.
     */
    private static boolean[] parenthesised(String[] tokens) {

        boolean[] result = new boolean[tokens.length];

        int depth = 0;

        for (int index = 0; index < tokens.length; index++) {

            result[index] = depth > 0 || tokens[index].startsWith("(");

            for (char symbol : tokens[index].toCharArray()) {

                if (symbol == '(') {
                    depth++;
                } else if (symbol == ')' && depth > 0) {
                    depth--;
                }
            }
        }

        return result;
    }

    /**
     * «ключ активации»: «активация» здесь — часть названия товара,
     * а не приписка продавца. Приписка «официальный» после «ключ»
     * при этом срезается: «… ключ официальный» → «… ключ».
     */
    private static boolean isKeyWordBefore(String[] tokens, int index) {

        if (index == 0
                || !KEY_WORDS.contains(bare(tokens[index - 1]))) {
            return false;
        }

        String token = bare(tokens[index]);

        return ACTIVATION_WORDS.stream().anyMatch(token::startsWith);
    }

    private static boolean isSellerTail(String part) {

        String lower = part.trim().toLowerCase(Locale.ROOT);

        return SELLER_TAIL_MARKERS.stream().anyMatch(lower::startsWith)
                || SELLER_COMPOUND_MARKERS.stream()
                .anyMatch(lower::startsWith);
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНОЕ
    // ==========================================

    private static void trimTrailingConnectors(List<String> head) {

        while (!head.isEmpty()) {

            if (!isConnector(head.get(head.size() - 1))) {
                return;
            }

            head.remove(head.size() - 1);
        }
    }

    /**
     * Убирает из названия карточки слова продавца: «iMazing ключ
     * активации официальный» → «iMazing ключ активации»,
     * «Подписка Notability Classic Навсегда Официальная активация
     * Нотабилити Про» → «Подписка Notability Classic Навсегда».
     * Условий тарифа они не несут.
     *
     * <p>Слово «активация» — тоже приписка, но после «ключ» оно
     * часть названия товара, поэтому пара «ключ активации»
     * сохраняется.</p>
     */
    private static void trimSellerWords(List<String> head) {

        String[] tokens = head.toArray(new String[0]);

        boolean[] protectedTokens = parenthesised(tokens);

        // Первое слово — название товара, его не трогаем.
        for (int index = 1; index < tokens.length; index++) {

            if (protectedTokens[index]
                    || !isSellerTail(bare(tokens[index]))
                    || isKeyWordBefore(tokens, index)) {
                continue;
            }

            head.subList(index, head.size()).clear();

            return;
        }
    }

    private static void trimLeadingSeparators(List<String> tail) {
        while (!tail.isEmpty()) {

            String first = tail.get(0);

            String lower = bare(first);

            boolean punctuation = lower.isEmpty()
                    ? SEPARATORS.contains(first)
                    || GLUE_TOKENS.contains(first)
                    : SEPARATORS.contains(lower);

            if (!punctuation) {
                return;
            }

            tail.remove(0);
        }
    }

    private static String join(List<String> tokens) {

        return SPACES.matcher(String.join(" ", tokens))
                .replaceAll(" ")
                .trim();
    }

    /**
     * Убирает знаки в конце названия карточки: «Подписка …,
     * официальная активация,» → «Подписка …». Скобки не трогает:
     * «(бонус)» и «(первая активация)» остаются.
     */
    private static String trimTrailingPunctuation(String value) {

        int end = value.length();

        while (end > 0
                && TRAILING_PUNCTUATION.indexOf(value.charAt(end - 1)) >= 0) {
            end--;
        }

        return value.substring(0, end).trim();
    }
}
