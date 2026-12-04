package com.digitalstore.service;

import com.digitalstore.dto.MarketplaceLinkForm;
import com.digitalstore.entity.MarketplaceLink;
import com.digitalstore.repository.MarketplaceLinkRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;

/**
 * Ссылки на маркетплейсы, где продавец представлен помимо сайта.
 *
 * <p>Список используется дважды: на странице «О магазине» как
 * карточки «Где ещё купить» и в разметке {@code sameAs}. Поэтому
 * в разметку попадают только видимые ссылки: скрытая карточка
 * означает, что продавец не хочет подтверждать этот аккаунт.</p>
 */
@Service
public class MarketplaceService {

    private final MarketplaceLinkRepository repository;

    public MarketplaceService(MarketplaceLinkRepository repository) {
        this.repository = repository;
    }

    // ==========================================
    // ВИТРИНА
    // ==========================================

    @Transactional(readOnly = true)
    public List<MarketplaceLink> getVisibleLinks() {

        return repository.findByVisibleTrueOrderBySortOrderAscIdAsc();
    }

    /**
     * Адреса для {@code OnlineStore.sameAs}: без скрытых
     * площадок и без дублей.
     */
    @Transactional(readOnly = true)
    public List<String> getSameAsUrls() {

        return getVisibleLinks()
                .stream()
                .map(MarketplaceLink::getUrl)
                .filter(url -> url != null && !url.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
    }

    @Transactional(readOnly = true)
    public long countVisible() {

        return repository.countByVisibleTrue();
    }

    // ==========================================
    // АДМИНКА
    // ==========================================

    @Transactional(readOnly = true)
    public List<MarketplaceLink> getAllLinks() {

        return repository.findAllByOrderBySortOrderAscIdAsc();
    }

    @Transactional(readOnly = true)
    public MarketplaceLink getLink(Long id) {

        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Площадка не найдена"
                ));
    }

    @Transactional(readOnly = true)
    public MarketplaceLinkForm getForm(Long id) {

        MarketplaceLink link = getLink(id);

        MarketplaceLinkForm form = new MarketplaceLinkForm();

        form.setName(link.getName());
        form.setUrl(link.getUrl());
        form.setNote(link.getNote());
        form.setSortOrder(link.getSortOrder());
        form.setVisible(link.isVisible());

        return form;
    }

    @Transactional
    public Long create(MarketplaceLinkForm form) {

        MarketplaceLink link = new MarketplaceLink();

        applyForm(link, form, null);

        return repository.save(link).getId();
    }

    @Transactional
    public void update(Long id, MarketplaceLinkForm form) {

        applyForm(getLink(id), form, id);
    }

    @Transactional
    public void setVisible(Long id, boolean visible) {

        getLink(id).setVisible(visible);
    }

    @Transactional
    public void delete(Long id) {

        repository.delete(getLink(id));
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    private void applyForm(
            MarketplaceLink link,
            MarketplaceLinkForm form,
            Long currentId
    ) {

        String name = form.getName() == null
                ? ""
                : form.getName().trim();

        if (name.isEmpty()) {

            throw new IllegalArgumentException(
                    "Укажите название площадки"
            );
        }

        String url = normalizeUrl(form.getUrl());

        boolean duplicate = currentId == null
                ? repository.existsByUrlIgnoreCase(url)
                : repository.existsByUrlIgnoreCaseAndIdNot(
                        url,
                        currentId
                );

        if (duplicate) {

            throw new IllegalArgumentException(
                    "Такая ссылка уже добавлена"
            );
        }

        link.setName(name);
        link.setUrl(url);
        link.setNote(trimToNull(form.getNote()));
        link.setSortOrder(
                form.getSortOrder() == null ? 0 : form.getSortOrder()
        );
        link.setVisible(form.isVisible());
    }

    /**
     * Ссылка должна вести на внешний http(s)-адрес:
     * внутренние пути и якоря в {@code sameAs} бессмысленны.
     */
    static String normalizeUrl(String rawUrl) {

        if (rawUrl == null || rawUrl.isBlank()) {

            throw new IllegalArgumentException(
                    "Укажите ссылку на магазин"
            );
        }

        String value = rawUrl.trim();

        String lowerCase = value.toLowerCase(Locale.ROOT);

        if (!lowerCase.startsWith("http://")
                && !lowerCase.startsWith("https://")) {

            throw new IllegalArgumentException(
                    "Ссылка должна начинаться с http:// или https://"
            );
        }

        if (!HtmlSanitizer.isSafeLinkUrl(value)) {

            throw new IllegalArgumentException(
                    "В ссылке есть недопустимые символы"
            );
        }

        return value;
    }

    private static String trimToNull(String value) {

        if (value == null) {
            return null;
        }

        String trimmed = value.trim();

        return trimmed.isEmpty() ? null : trimmed;
    }
}
