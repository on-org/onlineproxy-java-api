package ru.onlinesim.onlineproxy;

import java.util.List;

/**
 * Laravel paginator page ({@code orders().list()}).
 *
 * @param <T> item type
 */
public class Page<T> extends Model {
    private List<T> data;
    private Links links;
    private Meta meta;

    Page() {}

    /** @return items of this page */
    public List<T> data() {
        return Json.list(data);
    }

    public Links links() {
        return links;
    }

    public Meta meta() {
        return meta;
    }

    /** Links of a page. */
    public static final class Links extends Model {
        private String first;
        private String last;
        private String prev;
        private String next;

        private Links() {}

        public String first() {
            return first;
        }

        public String last() {
            return last;
        }

        /** @return may be {@code null} */
        public String prev() {
            return prev;
        }

        /** @return may be {@code null} */
        public String next() {
            return next;
        }
    }

    /** Paginator meta. */
    public static final class Meta extends Model {
        private int currentPage;
        private Integer from;
        private int lastPage;
        private List<Link> links;
        private String path;
        private int perPage;
        private Integer to;
        private int total;

        private Meta() {}

        public int currentPage() {
            return currentPage;
        }

        /** @return {@code null} on an empty page */
        public Integer from() {
            return from;
        }

        public int lastPage() {
            return lastPage;
        }

        public List<Link> links() {
            return Json.list(links);
        }

        public String path() {
            return path;
        }

        public int perPage() {
            return perPage;
        }

        /** @return {@code null} on an empty page */
        public Integer to() {
            return to;
        }

        public int total() {
            return total;
        }
    }

    /** A page link of the paginator meta. */
    public static final class Link extends Model {
        private String url;
        private String label;
        private Integer page;
        private boolean active;

        private Link() {}

        /** @return may be {@code null} */
        public String url() {
            return url;
        }

        public String label() {
            return label;
        }

        /** @return may be {@code null} */
        public Integer page() {
            return page;
        }

        public boolean active() {
            return active;
        }
    }
}
