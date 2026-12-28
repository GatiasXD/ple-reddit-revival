package cl.revival.reddit;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/** The same public lookup expressed in the two archives' query formats. */
final class ArchiveQuery {
    static final String PULL = "https://api.pullpush.io/reddit/search/";
    static final String ARCTIC = "https://arctic-shift.photon-reddit.com/api/";
    private static final Pattern ID = Pattern.compile("[a-z0-9]{1,18}");
    private static final String[] POST_FIELDS = {
        "subreddit", "subreddit_id", "title", "author", "score", "num_comments",
        "created_utc", "permalink", "url", "domain", "thumbnail", "is_self", "selftext",
        "link_flair_text", "locked", "archived", "spoiler", "stickied", "author_flair_text"
    };
    private static final String[] COMMENT_FIELDS = {
        "subreddit", "subreddit_id", "author", "score", "created_utc", "body", "permalink",
        "link_title", "link_permalink", "edited", "stickied", "distinguished", "is_submitter"
    };
    final String pullUrl;
    final String arcticUrl;
    final boolean comments;
    final String warmThread;
    private final String field;
    private final String value;
    private final Set<String> ids;

    static ArchiveQuery thread(String postId) throws Exception {
        return new ArchiveQuery(true, "link_id", postId, "");
    }

    static ArchiveQuery byId(boolean comments, String ids) throws Exception {
        return new ArchiveQuery(comments, "ids", ids, "");
    }

    static ArchiveQuery openPost(String id,boolean details) throws Exception {
        if(!id.matches("[a-z0-9]{1,18}"))throw new Source.Failure(400);
        return new ArchiveQuery(false,"ids",id,"",details?id:null);
    }

    static ArchiveQuery author(boolean comments, String author) throws Exception {
        return new ArchiveQuery(comments, "author", author, "");
    }

    static ArchiveQuery search(String community, String term) throws Exception {
        return new ArchiveQuery(false, "subreddit", community, term);
    }

    static ArchiveQuery discussions(String community) throws Exception {
        if (!RedditRevival.validSub(community)) throw new Source.Failure(400);
        return new ArchiveQuery(true, "subreddit", community, "");
    }

    boolean isDiscussionList() {
        return comments && field.equals("subreddit");
    }

    private ArchiveQuery(boolean comments, String field, String value, String term) throws Exception {
        this(comments,field,value,term,null);
    }

    private ArchiveQuery(boolean comments, String field, String value, String term, String warmThread) throws Exception {
        this.warmThread = warmThread;
        this.comments = comments;
        this.field = field;
        this.value = value;
        String pull = PULL + (comments ? "comment/?" : "submission/?");
        String arctic = ARCTIC + (comments ? "comments/" : "posts/");
        if (field.equals("ids")) {
            if (!value.matches("[a-zA-Z0-9]{1,18}(,[a-zA-Z0-9]{1,18}){0,24}")) throw new Source.Failure(400);
            ids = new HashSet<String>(Arrays.asList(value.toLowerCase(Locale.US).split(",")));
            pullUrl = pull + "ids=" + value + "&size=" + ids.size();
            arcticUrl = arctic + "ids?ids=" + value;
            return;
        }
        ids = null;
        String filter = field + "=" + Source.param(value);
        if (isDiscussionList()) {
            pullUrl = pull + filter + "&size=15";
            arcticUrl = null; // Optional Popular sample only. No extra lookup on the backup service.
        } else if (field.equals("link_id")) {
            if (!value.matches("[a-zA-Z0-9]{1,18}")) throw new Source.Failure(400);
            pullUrl = pull + filter + "&sort=asc&size=25";
            arcticUrl = arctic + "search?" + filter + "&sort=asc&limit=25&fields=id,author,body,score,parent_id,link_id,created_utc";
        } else {
            String keyword = term.isEmpty() ? "" : Source.param(term);
            pullUrl = pull + filter + (keyword.isEmpty() ? "" : "&q=" + keyword) + "&size=25";
            arcticUrl = arctic + "search?" + filter + "&limit=25&sort=desc" + (keyword.isEmpty() ? "" : "&title=" + keyword);
        }
    }

    // The submissions index may be days ahead of the comment index. Start with actual top-level
    // comments, then look up their posts in one batch. Never display an unverified parent.
    static Map<String,JSONArray> rootsByPost(JSONArray rows) throws Exception {
        Map<String,JSONArray> groups = new LinkedHashMap<String,JSONArray>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject c = rows.getJSONObject(i);
            String link = c.getString("link_id");
            if (!link.equals(c.getString("parent_id"))) continue;
            String id = link.substring(3);
            if (!groups.containsKey(id)) groups.put(id,new JSONArray());
            groups.get(id).put(c);
        }
        return groups;
    }

    static String discussionIds(Map<String,JSONArray> groups) {
        Map<String,JSONArray> remaining = new LinkedHashMap<String,JSONArray>(groups);
        StringBuilder ids = new StringBuilder();
        for (int i = 0; i < 6 && !remaining.isEmpty(); i++) {
            String best = null;
            for (String id : remaining.keySet()) {
                if (best == null || remaining.get(id).length() > remaining.get(best).length()) best = id;
            }
            if (i > 0) ids.append(',');
            ids.append(best);
            remaining.remove(best);
        }
        return ids.toString();
    }

    JSONArray discussions(Map<String,JSONArray> groups, String ids, JSONArray posts) throws Exception {
        JSONArray sample = new JSONArray();
        for (String id : ids.split(",")) {
            for (int i = 0; i < posts.length(); i++) {
                JSONObject post = posts.getJSONObject(i);
                if (!id.equals(post.getString("id")) || !value.equalsIgnoreCase(post.optString("subreddit"))) continue;
                JSONArray roots = groups.get(id);
                post.put("num_comments",Math.max(post.optInt("num_comments"),roots.length()));
                post.put("link_flair_text","Con comentarios · archivo");
                post.put("_rr_roots",roots);
                sample.put(post);
                if (sample.length() == 2) return sample;
                break;
            }
        }
        return sample;
    }

    // A few older snapshots contain bare base36 strings or numeric Reddit ids.
    private static String fullname(Object id, String prefix) {
        if (id == null || id == JSONObject.NULL) return "";
        String name = id instanceof Number ? Long.toString(((Number)id).longValue(), 36) : id.toString().toLowerCase(Locale.US);
        if (name.startsWith(prefix)) name = name.substring(3);
        return ID.matcher(name).matches() ? prefix + name : "";
    }

    /** Compact before caching. A single untrimmed page can exceed the phone's entire result cache. */
    JSONArray parse(String content) throws Exception {
        JSONObject envelope = new JSONObject(content);
        if (!envelope.isNull("error") && !Boolean.FALSE.equals(envelope.opt("error")) &&
                !envelope.optString("error").isEmpty()) throw new java.io.IOException("archive error");
        JSONArray input = envelope.getJSONArray("data");
        JSONArray output = new JSONArray();
        Set<String> seen = new HashSet<String>();
        boolean hasRoot = false;
        for (int i = 0; i < input.length() && output.length() < 25; i++) {
            JSONObject raw = input.optJSONObject(i);
            if (raw == null || !raw.isNull("removed_by_category") || raw.optBoolean("over_18") ||
                    raw.optBoolean("quarantine") || raw.optBoolean("promoted")) continue;
            String name = fullname(raw.opt("id"), comments ? "t1_" : "t3_");
            if (name.isEmpty()) continue;
            String id = name.substring(3);
            if (ids != null && !ids.contains(id)) continue;
            if ((field.equals("author") || field.equals("subreddit")) && !value.equalsIgnoreCase(raw.optString(field))) continue;
            JSONObject row = new JSONObject();
            for (String key : comments ? COMMENT_FIELDS : POST_FIELDS) {
                if (!raw.isNull(key)) row.put(key, raw.get(key));
            }
            row.put("id", id).put("name", name);
            if (comments) {
                String link = fullname(raw.opt("link_id"), "t3_");
                if (link.isEmpty() || (field.equals("link_id") && !link.equalsIgnoreCase("t3_" + value))) continue;
                if (!(row.opt("body") instanceof String)) continue;
                String body = row.getString("body").trim();
                if (body.isEmpty() || body.equals("[removed]") || body.equals("[deleted]")) continue;
                Object parent = raw.opt("parent_id");
                String parentId = link.equals(fullname(parent, "t3_")) ? link : fullname(parent, "t1_");
                if (parentId.isEmpty() || parentId.equals(name)) continue;
                row.put("link_id", link).put("parent_id", parentId);
                if (parentId.equals(link)) hasRoot = true;
            } else {
                if (!(row.opt("title") instanceof String) || !RedditRevival.validSub(row.optString("subreddit"))) continue;
                Models.enrich(row, raw);
                // Preserve the thumbnail and selected gallery URL if a preview is unusually large.
                JSONObject preview = row.optJSONObject("preview");
                if (preview != null && preview.toString().length() > 4096) row.remove("preview");
            }
            if (seen.add(id)) output.put(row);
        }
        // An incomplete snapshot containing only orphan replies cannot be rendered as a thread.
        return field.equals("link_id") && !hasRoot ? new JSONArray() : output;
    }
}
