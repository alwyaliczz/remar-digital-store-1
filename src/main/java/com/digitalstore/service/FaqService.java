package com.digitalstore.service;

import com.digitalstore.dto.FaqItemForm;
import com.digitalstore.entity.FaqGroup;
import com.digitalstore.entity.FaqItem;
import com.digitalstore.repository.FaqItemRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Вопросы и ответы магазина.
 *
 * <p>Публичные методы отдают только опубликованные вопросы,
 * сгруппированные по темам: страница {@code /faq}, разметка
 * {@code FAQPage} и {@code llms.txt} собираются из одного
 * списка, поэтому формулировки не расходятся.</p>
 */
@Service
public class FaqService {

    /**
     * Группа вопросов для витрины.
     *
     * @param group тема
     * @param items опубликованные вопросы темы
     */
    public record FaqGroupView(
            FaqGroup group,
            List<FaqItem> items
    ) {

        public String getLabel() {
            return group.getLabel();
        }

        public String getAnchor() {
            return group.getAnchor();
        }
    }

    private final FaqItemRepository repository;

    public FaqService(FaqItemRepository repository) {
        this.repository = repository;
    }

    // ==========================================
    // ВИТРИНА
    // ==========================================

    @Transactional(readOnly = true)
    public List<FaqItem> getPublishedItems() {

        return repository.findByPublishedTrueOrderBySortOrderAscIdAsc();
    }

    /**
     * Опубликованные вопросы по темам. Пустые группы
     * не выводятся: на странице не остаётся пустых блоков.
     */
    @Transactional(readOnly = true)
    public List<FaqGroupView> getPublishedGroups() {

        return groupByTopic(getPublishedItems());
    }

    @Transactional(readOnly = true)
    public long countPublished() {

        return repository.countByPublishedTrue();
    }

    // ==========================================
    // АДМИНКА
    // ==========================================

    @Transactional(readOnly = true)
    public List<FaqItem> getAllItems() {

        return sortByTopic(
                repository.findAllByOrderBySortOrderAscIdAsc()
        );
    }

    @Transactional(readOnly = true)
    public FaqItem getItem(Long id) {

        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Вопрос не найден"
                ));
    }

    @Transactional(readOnly = true)
    public FaqItemForm getForm(Long id) {

        FaqItem item = getItem(id);

        FaqItemForm form = new FaqItemForm();

        form.setGroup(item.getGroup());
        form.setQuestion(item.getQuestion());
        form.setAnswerHtml(item.getAnswerHtml());
        form.setSortOrder(item.getSortOrder());
        form.setPublished(item.isPublished());

        return form;
    }

    @Transactional
    public Long create(FaqItemForm form) {

        FaqItem item = new FaqItem();

        applyForm(item, form);

        return repository.save(item).getId();
    }

    @Transactional
    public void update(Long id, FaqItemForm form) {

        applyForm(getItem(id), form);
    }

    @Transactional
    public void setPublished(Long id, boolean published) {

        FaqItem item = getItem(id);

        item.setPublished(published);
        item.setUpdatedAt(LocalDateTime.now());
    }

    @Transactional
    public void delete(Long id) {

        repository.delete(getItem(id));
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    private void applyForm(FaqItem item, FaqItemForm form) {

        String answer = HtmlSanitizer.sanitizeContent(form.getAnswerHtml());

        if (answer == null) {

            throw new IllegalArgumentException(
                    "После очистки от разметки ответ пуст"
            );
        }

        String question = form.getQuestion() == null
                ? ""
                : form.getQuestion().trim();

        if (question.isEmpty()) {

            throw new IllegalArgumentException("Укажите вопрос");
        }

        item.setGroup(form.getGroup() == null
                ? FaqGroup.OTHER
                : form.getGroup());

        item.setQuestion(question);
        item.setAnswerHtml(answer);
        item.setPublished(form.isPublished());
        item.setSortOrder(
                form.getSortOrder() == null ? 0 : form.getSortOrder()
        );
        item.setUpdatedAt(LocalDateTime.now());
    }

    private static List<FaqGroupView> groupByTopic(List<FaqItem> items) {

        Map<FaqGroup, List<FaqItem>> grouped =
                new EnumMap<>(FaqGroup.class);

        for (FaqItem item : items) {

            if (item.getGroup() == null) {
                continue;
            }

            grouped.computeIfAbsent(
                    item.getGroup(),
                    key -> new ArrayList<>()
            ).add(item);
        }

        List<FaqGroupView> views = new ArrayList<>();

        for (FaqGroup group : FaqGroup.values()) {

            List<FaqItem> groupItems = grouped.get(group);

            if (groupItems != null && !groupItems.isEmpty()) {
                views.add(new FaqGroupView(group, List.copyOf(groupItems)));
            }
        }

        return views;
    }

    private static List<FaqItem> sortByTopic(List<FaqItem> items) {

        List<FaqItem> sorted = new ArrayList<>(items);

        sorted.sort((first, second) -> {

            int firstGroup = first.getGroup() == null
                    ? Integer.MAX_VALUE
                    : first.getGroup().ordinal();

            int secondGroup = second.getGroup() == null
                    ? Integer.MAX_VALUE
                    : second.getGroup().ordinal();

            if (firstGroup != secondGroup) {
                return Integer.compare(firstGroup, secondGroup);
            }

            int order = Integer.compare(
                    first.getSortOrder(),
                    second.getSortOrder()
            );

            if (order != 0) {
                return order;
            }

            return Long.compare(
                    first.getId() == null ? 0L : first.getId(),
                    second.getId() == null ? 0L : second.getId()
            );
        });

        return sorted;
    }
}

