package com.specmatch.core.common.web;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Guards pagination input from clients: caps the page size and drops sort properties that are
 * not explicitly allowed (an unknown property would otherwise surface as a 500).
 */
public final class Pageables {

    public static final int MAX_PAGE_SIZE = 100;

    private Pageables() {
    }

    public static Pageable sanitize(Pageable requested, Set<String> allowedSortProperties, Sort defaultSort) {
        int size = Math.min(Math.max(requested.getPageSize(), 1), MAX_PAGE_SIZE);
        List<Sort.Order> orders = new ArrayList<>();
        for (Sort.Order order : requested.getSort()) {
            if (allowedSortProperties.contains(order.getProperty())) {
                orders.add(order);
            }
        }
        Sort sort = orders.isEmpty() ? defaultSort : Sort.by(orders);
        return PageRequest.of(requested.getPageNumber(), size, sort);
    }
}
