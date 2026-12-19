package com.appointment.booking.service;

import com.appointment.booking.dto.PageResponse;
import com.appointment.booking.dto.ServiceRequest;
import com.appointment.booking.dto.ServiceResponse;
import com.appointment.booking.entity.ServiceItem;
import com.appointment.booking.exception.NotFoundException;
import com.appointment.booking.repository.ServiceItemRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/** Каталог услуг: публичный просмотр и управление для администратора. */
@Service
public class ServiceItemService {

    private static final Map<String, String> SORT_FIELDS = Map.of(
            "name", "name", "category", "category", "price", "price", "durationMinutes", "durationMinutes");

    private final ServiceItemRepository repository;

    public ServiceItemService(ServiceItemRepository repository) {
        this.repository = repository;
    }

    /** Активные услуги для клиентов; category — необязательный фильтр. */
    @Transactional(readOnly = true)
    public List<ServiceResponse> listActive(String category) {
        return repository.findByActiveTrueOrderByCategoryAscNameAsc().stream()
                .filter(s -> category == null || category.isBlank() || s.getCategory().equalsIgnoreCase(category))
                .map(DtoMapper::toService)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<String> categories() {
        return repository.findActiveCategories();
    }

    /** Клиент видит только активные услуги; админ (includeInactive=true) — любые. */
    @Transactional(readOnly = true)
    public ServiceResponse get(Long id, boolean includeInactive) {
        ServiceItem item = find(id);
        if (!item.isActive() && !includeInactive) {
            throw new NotFoundException("Service not found");
        }
        return DtoMapper.toService(item);
    }

    @Transactional(readOnly = true)
    public PageResponse<ServiceResponse> search(String query, String category, Boolean active,
                                                int page, int size, String sort, String dir) {
        Pageable pageable = PageRequests.of(page, size, sort, dir, SORT_FIELDS, "name");
        String like = PageRequests.likePattern(query);
        Specification<ServiceItem> spec = (root, q, cb) -> cb.conjunction();
        if (like != null) {
            spec = spec.and((root, q, cb) -> cb.or(
                    cb.like(cb.lower(root.<String>get("name")), like, '\\'),
                    cb.like(cb.lower(cb.coalesce(root.<String>get("description"), "")), like, '\\')));
        }
        if (category != null && !category.isBlank()) {
            spec = spec.and((root, q, cb) -> cb.equal(cb.lower(root.<String>get("category")), category.trim().toLowerCase()));
        }
        if (active != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("active"), active));
        }
        return PageResponse.of(repository.findAll(spec, pageable), DtoMapper::toService);
    }

    @Transactional
    public ServiceResponse create(ServiceRequest request) {
        ServiceItem item = new ServiceItem();
        apply(item, request);
        return DtoMapper.toService(repository.save(item));
    }

    @Transactional
    public ServiceResponse update(Long id, ServiceRequest request) {
        ServiceItem item = find(id);
        apply(item, request);
        return DtoMapper.toService(item);
    }

    /**
     * DELETE = мягкое удаление (active=false). Физически удалить нельзя: на услугу
     * ссылаются записи (внешний ключ), и история клиентов потеряла бы смысл.
     */
    @Transactional
    public void deactivate(Long id) {
        find(id).setActive(false);
    }

    @Transactional
    public ServiceResponse setActive(Long id, boolean active) {
        ServiceItem item = find(id);
        item.setActive(active);
        return DtoMapper.toService(item);
    }

    private void apply(ServiceItem item, ServiceRequest r) {
        item.setName(r.name().trim());
        item.setDescription(AuthService.blankToNull(r.description()));
        item.setCategory(r.category().trim());
        item.setDurationMinutes(r.durationMinutes());
        item.setPrice(r.price());
        if (r.active() != null) {
            item.setActive(r.active());
        }
    }

    ServiceItem find(Long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Service not found"));
    }
}
