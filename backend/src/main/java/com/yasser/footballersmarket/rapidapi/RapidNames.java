package com.yasser.footballersmarket.rapidapi;

import org.springframework.web.util.HtmlUtils;

// rapid sends player names html-escaped: O'Shea comes as "O&apos;Shea", and a 365 search for that
// finds nobody. &apos; first, since HtmlUtils only knows the html 4 entities and that one is not
// among them; HtmlUtils then takes care of the rest (&#39;, &amp;, &uuml;...)
public final class RapidNames {

    private RapidNames() {}

    public static String unescape(String name) {
        if (name == null) return null;
        return HtmlUtils.htmlUnescape(name.replace("&apos;", "'"));
    }
}
