package com.hutka.backend.car.catalog;

import com.hutka.backend.auth.User;
import com.hutka.backend.car.Car;
import com.hutka.backend.car.enums.ModerationStatus;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Условия выборки каталога: видимы одобренные машины с фотографиями и действующим владельцем. */
public final class CarSpecifications {

    private CarSpecifications() {}

    public static Specification<Car> publiclyVisible() {
        return (root, query, cb) -> {
            var partner = query.subquery(UUID.class);
            var user = partner.from(User.class);
            partner.select(user.get("id")).where(
                    cb.equal(user.get("id"), root.get("partnerId")), cb.isFalse(user.get("blocked")));
            return cb.and(cb.equal(root.get("moderationStatus"), ModerationStatus.approved),
                    cb.isFalse(root.get("hidden")), cb.isNotEmpty(root.<List<String>>get("photos")), cb.exists(partner));
        };
    }

    /** @param requireCoordinates true — только машины с координатами (для карты, раздел 4.2) */
    public static Specification<Car> catalog(CarCatalogFilter filter, boolean requireCoordinates) {
        Specification<Car> matchFilters = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (requireCoordinates) {
                predicates.add(cb.isNotNull(root.get("latitude")));
                predicates.add(cb.isNotNull(root.get("longitude")));
            }
            if (filter.fuelType() != null) {
                predicates.add(cb.equal(root.get("fuelType"), filter.fuelType()));
            }
            if (filter.transmission() != null) {
                predicates.add(cb.equal(root.get("transmission"), filter.transmission()));
            }
            if (filter.seats() != null) {
                predicates.add(cb.equal(root.get("seats"), filter.seats()));
            }
            if (filter.bodyType() != null && !filter.bodyType().isBlank()) {
                predicates.add(cb.equal(cb.lower(root.<String>get("bodyType")),
                        filter.bodyType().trim().toLowerCase(Locale.ROOT)));
            }
            BigDecimal minPrice = filter.minPrice();
            if (minPrice != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<BigDecimal>get("pricePerHour"), minPrice));
            }
            BigDecimal maxPrice = filter.maxPrice();
            if (maxPrice != null) {
                predicates.add(cb.lessThanOrEqualTo(root.<BigDecimal>get("pricePerHour"), maxPrice));
            }
            // Поиск: каждое слово запроса должно встретиться в марке или в модели
            Expression<String> make = cb.lower(root.<String>get("make"));
            Expression<String> model = cb.lower(root.<String>get("model"));
            for (String token : CatalogSearchText.tokens(filter.q())) {
                String pattern = CatalogSearchText.likeContains(token);
                predicates.add(cb.or(cb.like(make, pattern, '\\'), cb.like(model, pattern, '\\')));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return publiclyVisible().and(matchFilters);
    }
}
