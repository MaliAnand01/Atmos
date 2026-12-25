package com.itvedant.atmos.Service;

import org.springframework.web.util.HtmlUtils;

import java.util.Map;

// The look shared by every Atmos email. Mail apps ignore most CSS, so this uses tables and inline styles.
final class EmailLayout {

    static final String CYAN = "#00f0ff";
    static final String PINK = "#ff4d9d";
    private static final String FONT = "font-family:Helvetica,Arial,sans-serif;";

    private EmailLayout() {}

    // heading, intro, preview and note are plain text and get escaped; content must already be safe HTML
    static String page(String accent, String preview, String heading, String intro, String content,
                       String buttonText, String buttonUrl, String note) {
        String button = buttonText == null ? "" : """
                <table role="presentation" cellpadding="0" cellspacing="0" style="margin:28px 0 0;"><tr>
                <td bgcolor="%s" style="border-radius:10px;"><a href="%s" style="display:inline-block;padding:14px 26px;%sfont-size:16px;font-weight:bold;color:#0d0f14;text-decoration:none;">%s</a></td>
                </tr></table>""".formatted(accent, text(buttonUrl), FONT, text(buttonText));
        return """
                <!DOCTYPE html>
                <html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="color-scheme" content="dark"></head>
                <body style="margin:0;padding:0;background-color:#0d0f14;">
                <div style="display:none;max-height:0;overflow:hidden;">%s</div>
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" bgcolor="#0d0f14"><tr><td align="center" style="padding:32px 12px;">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="max-width:520px;">
                <tr><td style="padding:0 4px 18px;%sfont-size:15px;font-weight:bold;letter-spacing:4px;color:#ffffff;">ATMOS</td></tr>
                <tr><td bgcolor="#171a22" style="border-radius:16px;border-top:3px solid %s;padding:32px 24px;">
                <h1 style="margin:0 0 12px;%sfont-size:25px;line-height:1.25;color:#ffffff;">%s</h1>
                <p style="margin:0 0 24px;%sfont-size:16px;line-height:1.55;color:#b6bfcd;">%s</p>
                %s%s
                </td></tr>
                <tr><td style="padding:20px 4px 0;%sfont-size:13px;line-height:1.5;color:#8b95a5;">%s</td></tr>
                </table></td></tr></table></body></html>
                """.formatted(text(preview), FONT, accent, FONT, text(heading), FONT, text(intro), content, button, FONT, text(note));
    }

    static String details(Map<String, String> rows) {
        StringBuilder html = new StringBuilder("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\">");
        rows.forEach((label, value) -> html.append("""
                <tr><td valign="top" style="padding:11px 12px 11px 0;border-top:1px solid #2a2e3a;%sfont-size:14px;color:#8b95a5;white-space:nowrap;">%s</td>
                <td align="right" style="padding:11px 0;border-top:1px solid #2a2e3a;%sfont-size:15px;font-weight:bold;color:#ffffff;">%s</td></tr>
                """.formatted(FONT, text(label), FONT, text(value))));
        return html.append("</table>").toString();
    }

    // Names and titles are typed by users, so they must not be able to add links or HTML
    private static String text(String value) {
        return HtmlUtils.htmlEscape(value == null ? "" : value, "UTF-8");
    }
}
