package com.liusuwan.netease;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class NeteaseApi {
    private static final String BASE_URL = "https://music.163.com";
    private static final String BASE_COOKIE = "appver=2.0.2; os=pc;";
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
                    + "AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/120.0.0.0 Safari/537.36";
    private static final Pattern QUERY_ID = Pattern.compile("[?&]id=(\\d+)");
    private static final Pattern PATH_ID = Pattern.compile("/(\\d+)");

    private String cookie;

    public NeteaseApi(String cookie) {
        setCookie(cookie);
    }

    public void setCookie(String cookie) {
        if (cookie == null || cookie.trim().length() == 0) {
            this.cookie = BASE_COOKIE;
            return;
        }
        String value = cookie.trim();
        if (value.toLowerCase(Locale.US).startsWith("music_u")) {
            value = BASE_COOKIE + " " + value;
        }
        this.cookie = value;
    }

    public List<Song> searchSongs(String keyword, int limit) throws Exception {
        JSONObject response = post("/search/get",
                json("s", keyword, "type", 1, "limit", limit, "offset", 0));
        JSONObject result = response.optJSONObject("result");
        return parseSongs(result == null ? null : result.optJSONArray("songs"));
    }

    public List<JSONObject> searchArtists(String keyword, int limit) throws Exception {
        JSONObject response = post("/search/get",
                json("s", keyword, "type", 100, "limit", limit, "offset", 0));
        JSONObject result = response.optJSONObject("result");
        JSONArray artists = result == null ? null : result.optJSONArray("artists");
        List<JSONObject> output = new ArrayList<JSONObject>();
        if (artists == null) {
            return output;
        }
        for (int i = 0; i < artists.length(); i++) {
            JSONObject artist = artists.optJSONObject(i);
            if (artist != null) {
                JSONObject item = new JSONObject();
                item.put("id", artist.optLong("id"));
                item.put("name", artist.optString("name", ""));
                output.add(item);
            }
        }
        return output;
    }

    public List<Song> getArtistHotSongs(long artistId) throws Exception {
        JSONObject response = post("/artist/top/song", json("id", artistId));
        return parseSongs(response.optJSONArray("songs"));
    }

    public JSONObject getPlaylistDetail(long playlistId) throws Exception {
        JSONObject response = post("/v6/playlist/detail",
                json("id", playlistId, "n", 100000, "s", 8));
        JSONObject playlist = response.optJSONObject("playlist");
        return playlist == null ? new JSONObject() : playlist;
    }

    public List<Song> songsFromPlaylist(JSONObject playlist) {
        return parseSongs(playlist == null ? null : playlist.optJSONArray("tracks"));
    }

    public List<JSONObject> getToplist() throws Exception {
        JSONArray lists = post("/toplist", "{}").optJSONArray("list");
        List<JSONObject> output = new ArrayList<JSONObject>();
        if (lists == null) {
            return output;
        }
        for (int i = 0; i < lists.length(); i++) {
            JSONObject list = lists.optJSONObject(i);
            if (list != null) {
                JSONObject item = new JSONObject();
                item.put("id", list.optLong("id"));
                item.put("name", list.optString("name", ""));
                item.put("updateFrequency", list.optString("updateFrequency", ""));
                output.add(item);
            }
        }
        return output;
    }

    public List<Song> getDailyRecommendSongs() throws Exception {
        JSONObject response = post("/v1/discovery/recommend/songs", "{}");
        JSONObject data = response.optJSONObject("data");
        return parseSongs(data == null ? null : data.optJSONArray("dailySongs"));
    }

    public Song getSongDetail(long songId) throws Exception {
        String ids = "[" + songId + "]";
        String c = "[{\"id\": " + songId + "}]";
        JSONObject response = post("/v3/song/detail", json("c", c, "ids", ids));
        JSONArray songs = response.optJSONArray("songs");
        JSONObject song = songs == null ? null : songs.optJSONObject(0);
        return song == null ? null : parseSong(song);
    }

    public JSONObject getSongUrl(long songId, String level) throws Exception {
        String ids = "[" + songId + "]";
        try {
            JSONObject response = post("/song/enhance/player/url/v1",
                    json("ids", ids, "level", level, "encodeType", "mp3"));
            JSONObject first = firstData(response);
            if (first != null && first.optString("url", "").length() > 0) {
                return first;
            }
        } catch (Exception ignored) {
        }

        int bitrate = 320000;
        if ("standard".equals(level)) {
            bitrate = 128000;
        } else if ("higher".equals(level)) {
            bitrate = 192000;
        }
        try {
            JSONObject response = post("/song/enhance/player/url",
                    json("ids", ids, "br", bitrate));
            JSONObject first = firstData(response);
            if (first != null) {
                return first;
            }
        } catch (Exception ignored) {
        }
        return new JSONObject();
    }

    public String getLyric(long songId) throws Exception {
        try {
            JSONObject response = post("/song/lyric",
                    json("id", songId, "lv", -1, "kv", -1, "tv", -1, "rv", -1,
                            "os", "pc"));
            JSONObject lrc = response.optJSONObject("lrc");
            return lrc == null ? "" : lrc.optString("lyric", "");
        } catch (Exception ignored) {
            return "";
        }
    }

    public List<JSONObject> getHotComments(long songId, int limit) throws Exception {
        JSONObject response = post("/v1/resource/comments/R_SO_4_" + songId,
                json("rid", songId, "limit", limit, "offset", 0,
                        "total", "true", "csrf_token", ""));
        JSONArray hot = response.optJSONArray("hotComments");
        if (hot == null) {
            hot = response.optJSONArray("comments");
        }
        List<JSONObject> output = new ArrayList<JSONObject>();
        if (hot == null) {
            return output;
        }
        for (int i = 0; i < hot.length(); i++) {
            JSONObject comment = hot.optJSONObject(i);
            if (comment == null) {
                continue;
            }
            JSONObject item = new JSONObject();
            JSONObject user = comment.optJSONObject("user");
            item.put("user", user == null ? "" : user.optString("nickname", ""));
            item.put("content", comment.optString("content", ""));
            item.put("liked", comment.optLong("likedCount", 0L));
            output.add(item);
        }
        return output;
    }

    public static String extractId(String text) {
        String value = text.trim();
        boolean digits = value.length() > 0;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < '0' || c > '9') {
                digits = false;
                break;
            }
        }
        if (digits) {
            return value;
        }
        Matcher matcher = QUERY_ID.matcher(value);
        if (matcher.find()) {
            return matcher.group(1);
        }
        matcher = PATH_ID.matcher(value);
        if (matcher.find()) {
            return matcher.group(1);
        }
        throw new IllegalArgumentException("无法从输入中解析 ID: " + value);
    }

    private JSONObject post(String path, String requestJson) throws Exception {
        String[] encrypted = WeapiCrypto.encrypt(requestJson);
        String form = "params=" + URLEncoder.encode(encrypted[0], "UTF-8")
                + "&encSecKey=" + URLEncoder.encode(encrypted[1], "UTF-8");
        byte[] body = form.getBytes("UTF-8");
        HttpURLConnection connection = (HttpURLConnection) new URL(
                BASE_URL + "/weapi" + path).openConnection();
        try {
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(40000);
            connection.setDoOutput(true);
            connection.setUseCaches(false);
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Referer", BASE_URL + "/");
            connection.setRequestProperty("Cookie", cookie);
            connection.setRequestProperty("Content-Type",
                    "application/x-www-form-urlencoded; charset=UTF-8");
            connection.setFixedLengthStreamingMode(body.length);
            OutputStream output = connection.getOutputStream();
            try {
                output.write(body);
            } finally {
                output.close();
            }

            int status = connection.getResponseCode();
            InputStream input = status >= 400
                    ? connection.getErrorStream() : connection.getInputStream();
            String response = input == null ? "" : readFully(input);
            if (status < 200 || status >= 300) {
                throw new IOException("HTTP " + status + " from " + path);
            }
            return new JSONObject(response);
        } finally {
            connection.disconnect();
        }
    }

    private static String readFully(InputStream input) throws IOException {
        InputStreamReader reader = new InputStreamReader(input, "UTF-8");
        try {
            StringBuilder result = new StringBuilder();
            char[] buffer = new char[4096];
            int count;
            while ((count = reader.read(buffer)) != -1) {
                result.append(buffer, 0, count);
            }
            return result.toString();
        } finally {
            reader.close();
        }
    }

    private static JSONObject firstData(JSONObject response) {
        JSONArray data = response.optJSONArray("data");
        return data == null ? null : data.optJSONObject(0);
    }

    private static List<Song> parseSongs(JSONArray songs) {
        List<Song> output = new ArrayList<Song>();
        if (songs == null) {
            return output;
        }
        for (int i = 0; i < songs.length(); i++) {
            JSONObject song = songs.optJSONObject(i);
            if (song != null) {
                output.add(parseSong(song));
            }
        }
        return output;
    }

    private static Song parseSong(JSONObject value) {
        Song song = new Song();
        song.id = value.optLong("id");
        song.name = value.optString("name", "");
        song.artists = joinArtists(value);

        JSONObject album = value.optJSONObject("album");
        if (album == null) {
            album = value.optJSONObject("al");
        }
        song.album = album == null ? "" : album.optString("name", "");
        song.coverUrl = album == null ? "" : album.optString("picUrl", "");
        song.publishTime = value.optLong("publishTime", 0L);
        if (song.publishTime == 0L && album != null) {
            song.publishTime = album.optLong("publishTime", 0L);
        }
        song.fee = feeText(value.optInt("fee", 0));
        return song;
    }

    private static String joinArtists(JSONObject song) {
        JSONArray artists = song.optJSONArray("ar");
        if (artists == null || artists.length() == 0) {
            artists = song.optJSONArray("artists");
        }
        if (artists == null) {
            return "";
        }
        StringBuilder result = new StringBuilder();
        boolean first = true;
        for (int i = 0; i < artists.length(); i++) {
            JSONObject artist = artists.optJSONObject(i);
            if (artist != null) {
                if (!first) {
                    result.append('/');
                }
                result.append(artist.optString("name", ""));
                first = false;
            }
        }
        return result.toString();
    }

    private static String feeText(int fee) {
        if (fee == 0 || fee == 8) {
            return "免费";
        }
        if (fee == 1) {
            return "VIP";
        }
        if (fee == 4) {
            return "付费";
        }
        return String.valueOf(fee);
    }

    private static String json(Object... pairs) {
        StringBuilder result = new StringBuilder("{");
        for (int i = 0; i < pairs.length; i += 2) {
            if (i > 0) {
                result.append(", ");
            }
            result.append(JSONObject.quote((String) pairs[i])).append(": ");
            Object value = pairs[i + 1];
            if (value == null) {
                result.append("null");
            } else if (value instanceof String) {
                result.append(JSONObject.quote((String) value));
            } else {
                result.append(value);
            }
        }
        return result.append('}').toString();
    }
}
