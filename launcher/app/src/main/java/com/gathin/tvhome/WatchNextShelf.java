package com.gathin.tvhome;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.database.Cursor;
import android.media.tv.TvContract;
import android.os.Handler;

import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The apps' Continue watching rows (TvContract.WatchNextPrograms) for the top shelf's cards (config.xml,
 * continue_watching). Read on one background thread when Home resumes and when the table changes; the filtering and
 * grouping are plain Java (select) so a JVM test covers them. docs/watch-next.md has the provider's rules: no
 * selection (a caller without ACCESS_ALL_EPG_DATA gets a SecurityException) and a named projection.
 */
final class WatchNextShelf {

    static final String PERMISSION = "android.permission.READ_TV_LISTINGS";
    static final int MAX_PER_APP = 8;
    /** A row last engaged longer ago than this is stale (rows linger for months on some apps). */
    static final long MAX_AGE_MS = 60L * 24 * 60 * 60 * 1000;
    /** A "continue" row this far into its video is as good as finished. */
    static final float DONE_AT = 0.95f;
    private static final long DEBOUNCE_MS = 500;

    /** watch_next_type 0: the viewer stopped part-way, as against 1 (next episode) and 2 (new). */
    private static final int TYPE_CONTINUE = 0;

    private static final String[] PROJECTION = {
            TvContract.WatchNextPrograms.COLUMN_PACKAGE_NAME,
            TvContract.WatchNextPrograms.COLUMN_TITLE,
            TvContract.WatchNextPrograms.COLUMN_EPISODE_TITLE,
            TvContract.WatchNextPrograms.COLUMN_SEASON_DISPLAY_NUMBER,
            TvContract.WatchNextPrograms.COLUMN_EPISODE_DISPLAY_NUMBER,
            TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI,
            TvContract.WatchNextPrograms.COLUMN_THUMBNAIL_URI,
            TvContract.WatchNextPrograms.COLUMN_INTENT_URI,
            TvContract.WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE,
            TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS,
            TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS,
            TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS,
            TvContract.WatchNextPrograms.COLUMN_TYPE,
            TvContract.WatchNextPrograms.COLUMN_SHORT_DESCRIPTION,
    };

    /** One row of the table, as the cards need it. Unknown numbers are -1, unknown texts null. */
    static final class Item {
        final String pkg, title, episodeTitle, season, episode, poster, thumbnail, intentUri, description;
        final int watchNextType;
        final long engagedMs, positionMs, durationMs;
        final int mediaType;

        Item(String pkg, String title, String episodeTitle, String season, String episode, String poster,
             String thumbnail, String intentUri, int watchNextType, long engagedMs, long positionMs,
             long durationMs, int mediaType, String description) {
            this.pkg = pkg;
            this.title = title;
            this.episodeTitle = episodeTitle;
            this.season = season;
            this.episode = episode;
            this.poster = poster;
            this.thumbnail = thumbnail;
            this.intentUri = intentUri;
            this.watchNextType = watchNextType;
            this.engagedMs = engagedMs;
            this.positionMs = positionMs;
            this.durationMs = durationMs;
            this.mediaType = mediaType;
            this.description = description;
        }

        /** Share of the video watched, 0 to 1, or -1 when the app did not say. */
        float progress() {
            if (durationMs <= 0 || positionMs < 0) return -1f;
            return Math.min(1f, (float) positionMs / durationMs);
        }

        /** The artwork to draw: the poster art, else the thumbnail; null when there is neither. */
        String art() {
            return !isEmpty(poster) ? poster : !isEmpty(thumbnail) ? thumbnail : null;
        }

        /** "S1 · E4", "E4" or "S1", or null for a film (no display numbers). */
        String episodeLabel() {
            boolean s = !isEmpty(season), e = !isEmpty(episode);
            if (s && e) return "T" + season.trim() + " · E" + episode.trim();
            if (e) return "E" + episode.trim();
            if (s) return "T" + season.trim();
            return null;
        }

        /** "Movie", "Series" or null: the row's type column. Episodes and seasons count as a series. */
        String kind() {
            switch (mediaType) {
                case TvContract.PreviewPrograms.TYPE_MOVIE:
                    return "Película";
                case TvContract.PreviewPrograms.TYPE_TV_SERIES:
                case TvContract.PreviewPrograms.TYPE_TV_SEASON:
                case TvContract.PreviewPrograms.TYPE_TV_EPISODE:
                    return "Serie";
                default:
                    return null;
            }
        }

        /** Browse mode's small line over the title: "Series \u00B7 S2 \u00B7 E132", "Movie", or null. */
        String meta() {
            String kind = kind(), label = episodeLabel();
            if (kind != null && label != null) return kind + " \u00B7 " + label;
            return kind != null ? kind : label;
        }

        /** Browse mode's text under the title: the episode's title, then the description on the next line. */
        String detail() {
            boolean t = !isEmpty(episodeTitle), d = !isEmpty(description);
            if (t && d) return episodeTitle.trim() + "\n" + description.trim();
            if (t) return episodeTitle.trim();
            return d ? description.trim() : null;
        }

        /** The card's second line: the episode label, then the episode's own title when there is one. */
        String subtitle() {
            String label = episodeLabel();
            boolean t = !isEmpty(episodeTitle);
            if (label != null && t) return label + " · " + episodeTitle.trim();
            if (label != null) return label;
            return t ? episodeTitle.trim() : null;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Item)) return false;
            Item i = (Item) o;
            return watchNextType == i.watchNextType && engagedMs == i.engagedMs && positionMs == i.positionMs
                    && durationMs == i.durationMs && mediaType == i.mediaType && Objects.equals(pkg, i.pkg)
                    && Objects.equals(title, i.title) && Objects.equals(episodeTitle, i.episodeTitle)
                    && Objects.equals(season, i.season) && Objects.equals(episode, i.episode)
                    && Objects.equals(poster, i.poster) && Objects.equals(thumbnail, i.thumbnail)
                    && Objects.equals(intentUri, i.intentUri) && Objects.equals(description, i.description);
        }

        @Override
        public int hashCode() {
            return Objects.hash(pkg, title, episodeTitle, season, episode, poster, thumbnail, intentUri,
                    watchNextType, engagedMs, positionMs, durationMs, mediaType, description);
        }
    }

    private static boolean isEmpty(String s) {
        return s == null || s.trim().isEmpty();
    }

    /**
     * What the shelf shows per app: rows without a deep link or a title dropped, rows last engaged over MAX_AGE_MS ago
     * (when the app set a time) dropped, "continue" rows at DONE_AT or more dropped; then newest engagement first and
     * at most MAX_PER_APP each, grouped by package in the order the newest row of each appears.
     */
    static Map<String, List<Item>> select(List<Item> rows, long nowMs) {
        List<Item> kept = new ArrayList<>();
        for (Item r : rows) {
            if (isEmpty(r.pkg) || isEmpty(r.intentUri) || (isEmpty(r.title) && isEmpty(r.episodeTitle))) continue;
            if (r.engagedMs > 0 && nowMs - r.engagedMs > MAX_AGE_MS) continue;
            if (r.watchNextType == TYPE_CONTINUE && r.progress() >= DONE_AT) continue;
            kept.add(r);
        }
        Collections.sort(kept, new Comparator<Item>() {
            @Override
            public int compare(Item a, Item b) {
                return Long.compare(b.engagedMs, a.engagedMs);   // stable: rows without a time keep the table's order
            }
        });
        Map<String, List<Item>> byApp = new LinkedHashMap<>();
        for (Item r : kept) {
            List<Item> list = byApp.get(r.pkg);
            if (list == null) {
                list = new ArrayList<>();
                byApp.put(r.pkg, list);
            }
            if (list.size() < MAX_PER_APP) list.add(r);
        }
        return byApp;
    }

    /** A channel an app publishes for Home (TvContract.Channels, TYPE_PREVIEW), with its programs in order. */
    static final class Channel {
        final String pkg, name;
        final boolean browsable;
        final List<Item> items = new ArrayList<>();

        Channel(String pkg, String name, boolean browsable) {
            this.pkg = pkg;
            this.name = name == null ? "" : name.trim();
            this.browsable = browsable;
        }

        /** The viewer's own lists first, then the app's recommendations, then whatever it marks for Home. */
        int rank() {
            String n = name.toLowerCase(java.util.Locale.ROOT);
            if (n.contains("mi lista") || n.contains("my list") || n.contains("watchlist")) return 0;
            if (n.contains("suscripciones") || n.contains("subscriptions")) return 1;
            if (n.contains("recom")) return 2;
            return browsable ? 3 : 4;
        }
    }

    /** One app's strip: the cards and the line that says where they come from. */
    static final class Strip {
        final String label;
        final List<Item> items;

        Strip(String label, List<Item> items) {
            this.label = label;
            this.items = items;
        }
    }

    static final String CONTINUE_LABEL = "Seguir viendo";

    /**
     * Each app's strip: what the viewer has under way (watch_next_type 0 and 1) first, then the app's best channel up
     * to MAX_PER_APP, or its other Watch Next rows when it has no channel. A title never shows twice.
     */
    static Map<String, Strip> strips(Map<String, List<Item>> watchNext, List<Channel> channels) {
        Map<String, Channel> best = new LinkedHashMap<>();
        for (Channel c : channels) {
            if (c.items.isEmpty()) continue;
            Channel have = best.get(c.pkg);
            if (have == null || c.rank() < have.rank()) best.put(c.pkg, c);
        }
        java.util.Set<String> apps = new java.util.LinkedHashSet<>(watchNext.keySet());
        apps.addAll(best.keySet());
        Map<String, Strip> out = new LinkedHashMap<>();
        for (String pkg : apps) {
            List<Item> cards = new ArrayList<>(), others = new ArrayList<>();
            java.util.Set<String> seen = new java.util.HashSet<>();
            List<Item> rows = watchNext.get(pkg);
            if (rows != null) {
                for (Item r : rows) {
                    if (r.watchNextType != TYPE_CONTINUE && r.watchNextType != 1) others.add(r);
                    else if (seen.add(key(r))) cards.add(r);
                }
            }
            boolean own = !cards.isEmpty();
            Channel c = best.get(pkg);
            String name = c != null ? c.name : "Novedades";
            boolean more = false;
            for (Item r : c != null ? c.items : others) {
                if (cards.size() >= MAX_PER_APP) break;
                if (isEmpty(r.intentUri) || isEmpty(r.title) && isEmpty(r.episodeTitle) || !seen.add(key(r))) continue;
                cards.add(r);
                more = true;
            }
            if (cards.isEmpty()) continue;
            String label = !own ? name : more && !name.isEmpty() ? CONTINUE_LABEL + " · " + name : CONTINUE_LABEL;
            out.put(pkg, new Strip(label, Collections.unmodifiableList(cards)));
        }
        return out;
    }

    /** The label as shown: a channel named like its app says nothing, and a few apps name theirs only in English. */
    static String readable(String label, String app) {
        String prefix = CONTINUE_LABEL + " · ", name = label;
        boolean own = label.startsWith(prefix);
        if (own) name = label.substring(prefix.length());
        if (name.equalsIgnoreCase(app) || name.equalsIgnoreCase("Featured Content")) name = "Destacados";
        else if (name.equalsIgnoreCase("Recommended For You")) name = "Recomendado para ti";
        return own ? prefix + name : name;
    }

    private static String key(Item r) {
        return (isEmpty(r.title) ? r.episodeTitle : r.title).trim().toLowerCase(java.util.Locale.ROOT);
    }

    private final Context context;
    private final Handler main;
    private final Runnable onChanged;
    private final ExecutorService reader = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "watch-next");
        t.setDaemon(true);
        return t;
    });
    private final ContentObserver observer;
    private final Runnable debounced = this::refresh;
    private boolean observing;
    /** Replaced whole on the main thread; the lists in it are never changed. */
    private Map<String, Strip> shelf = Collections.emptyMap();
    private volatile boolean closed;

    /** onChanged runs on the main thread after every read, whether or not anything differs. */
    WatchNextShelf(Context context, Handler main, Runnable onChanged) {
        this.context = context.getApplicationContext();
        this.main = main;
        this.onChanged = onChanged;
        observer = new ContentObserver(main) {
            @Override
            public void onChange(boolean selfChange) {
                main.removeCallbacks(debounced);
                main.postDelayed(debounced, DEBOUNCE_MS);
            }
        };
    }

    boolean permitted() {
        return context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED;
    }

    /** The app's cards, newest first; empty when it has none or the feature has no permission. */
    List<Item> itemsFor(String pkg) {
        Strip strip = pkg == null ? null : shelf.get(pkg);
        return strip == null ? Collections.<Item>emptyList() : strip.items;
    }

    /** Where the app's cards come from: "Seguir viendo", the channel's name, or both. */
    String labelFor(String pkg) {
        Strip strip = pkg == null ? null : shelf.get(pkg);
        return strip == null ? "" : strip.label;
    }

    /** Home is in front: read now and again whenever the table changes. */
    void start() {
        if (!observing && permitted()) {
            try {
                context.getContentResolver().registerContentObserver(
                        TvContract.WatchNextPrograms.CONTENT_URI, true, observer);
                context.getContentResolver().registerContentObserver(
                        TvContract.PreviewPrograms.CONTENT_URI, true, observer);
                observing = true;
            } catch (SecurityException ignored) {
                // Permission taken away since the check: the read below reports nothing.
            }
        }
        refresh();
    }

    void stop() {
        main.removeCallbacks(debounced);
        if (observing) context.getContentResolver().unregisterContentObserver(observer);
        observing = false;
    }

    void shutdown() {
        closed = true;
        stop();
        reader.shutdownNow();
    }

    void refresh() {
        if (closed) return;
        if (!permitted()) {
            publish(Collections.<String, Strip>emptyMap());
            return;
        }
        try {
            reader.execute(() -> publish(strips(
                    select(read(context.getContentResolver()), System.currentTimeMillis()),
                    readChannels(context.getContentResolver()))));
        } catch (RuntimeException ignored) {
            // Shut down while a refresh was queued.
        }
    }

    private void publish(Map<String, Strip> next) {
        main.post(() -> {
            if (closed) return;
            shelf = next;
            onChanged.run();
        });
    }

    /** The whole table with the named columns and no selection; an unreadable table is an empty one. */
    private static List<Item> read(ContentResolver resolver) {
        List<Item> rows = new ArrayList<>();
        try (Cursor c = resolver.query(TvContract.WatchNextPrograms.CONTENT_URI, PROJECTION, null, null, null)) {
            if (c == null) return rows;
            while (c.moveToNext()) {
                rows.add(new Item(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4),
                        c.getString(5), c.getString(6), c.getString(7), c.isNull(8) ? -1 : c.getInt(8),
                        c.isNull(9) ? -1 : c.getLong(9), c.isNull(10) ? -1 : c.getLong(10),
                        c.isNull(11) ? -1 : c.getLong(11), c.isNull(12) ? -1 : c.getInt(12), c.getString(13)));
            }
        } catch (RuntimeException e) {
            // SecurityException without the permission, SQLiteException on a TV whose table lacks a column.
            rows.clear();
        }
        return rows;
    }

    private static final String[] PREVIEW_PROJECTION = {
            TvContract.PreviewPrograms.COLUMN_CHANNEL_ID,
            TvContract.PreviewPrograms.COLUMN_TITLE,
            TvContract.PreviewPrograms.COLUMN_EPISODE_TITLE,
            TvContract.PreviewPrograms.COLUMN_SEASON_DISPLAY_NUMBER,
            TvContract.PreviewPrograms.COLUMN_EPISODE_DISPLAY_NUMBER,
            TvContract.PreviewPrograms.COLUMN_POSTER_ART_URI,
            TvContract.PreviewPrograms.COLUMN_THUMBNAIL_URI,
            TvContract.PreviewPrograms.COLUMN_INTENT_URI,
            TvContract.PreviewPrograms.COLUMN_TYPE,
            TvContract.PreviewPrograms.COLUMN_SHORT_DESCRIPTION,
            TvContract.PreviewPrograms.COLUMN_WEIGHT,
    };

    /** Every app's Home channels with their programs, heaviest first (the app's own order); none when unreadable. */
    private static List<Channel> readChannels(ContentResolver resolver) {
        Map<Long, Channel> byId = new LinkedHashMap<>();
        try (Cursor c = resolver.query(TvContract.Channels.CONTENT_URI, new String[]{
                TvContract.Channels._ID, TvContract.Channels.COLUMN_PACKAGE_NAME, TvContract.Channels.COLUMN_DISPLAY_NAME,
                TvContract.Channels.COLUMN_TYPE, TvContract.Channels.COLUMN_BROWSABLE}, null, null, null)) {
            while (c != null && c.moveToNext()) {
                if (TvContract.Channels.TYPE_PREVIEW.equals(c.getString(3))) {
                    byId.put(c.getLong(0), new Channel(c.getString(1), c.getString(2), c.getInt(4) == 1));
                }
            }
        } catch (RuntimeException e) {
            return new ArrayList<>();
        }
        List<Object[]> rows = new ArrayList<>();
        try (Cursor c = resolver.query(TvContract.PreviewPrograms.CONTENT_URI, PREVIEW_PROJECTION, null, null, null)) {
            while (c != null && c.moveToNext()) {
                Channel ch = byId.get(c.getLong(0));
                if (ch == null) continue;
                rows.add(new Object[]{c.getLong(10), ch, new Item(ch.pkg, c.getString(1), c.getString(2), c.getString(3),
                        c.getString(4), c.getString(5), c.getString(6), c.getString(7), -1, -1, -1, -1,
                        c.isNull(8) ? -1 : c.getInt(8), c.getString(9))});
            }
        } catch (RuntimeException e) {
            return new ArrayList<>();
        }
        Collections.sort(rows, (a, b) -> Long.compare((Long) b[0], (Long) a[0]));   // stable
        for (Object[] r : rows) ((Channel) r[1]).items.add((Item) r[2]);
        return new ArrayList<>(byId.values());
    }

    /**
     * The deep link, held to the app that published it: another app's component, a selector or a URI grant in the
     * row is refused or taken off, so a row can only ever open its own app.
     */
    static Intent intentFor(String intentUri, String pkg) {
        Intent deep = intentFor(intentUri);
        if (deep == null) return null;
        if (deep.getComponent() != null && !pkg.equals(deep.getComponent().getPackageName())) return null;
        deep.setSelector(null);
        deep.setPackage(pkg);
        deep.setFlags(deep.getFlags() & ~(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION));
        return deep;
    }

    /** The deep link as an Intent, or null when it does not parse. */
    static Intent intentFor(String intentUri) {
        try {
            return Intent.parseUri(intentUri, Intent.URI_INTENT_SCHEME);
        } catch (URISyntaxException | RuntimeException e) {
            return null;
        }
    }
}
