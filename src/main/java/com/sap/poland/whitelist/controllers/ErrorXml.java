package com.sap.poland.whitelist.controllers;

/**
 * Builds the {@code <Error>} response body. The message may contain caller-controlled
 * data (e.g. an unexpected element name from the request), so it has to be XML-escaped
 * to prevent XML injection into the response (CWE-91).
 */
final class ErrorXml {

    private ErrorXml() {
    }

    static String wrap(String message) {
        return "<Error>" + escape(message) + "</Error>";
    }

    static String escape(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&':
                    sb.append("&amp;");
                    break;
                case '<':
                    sb.append("&lt;");
                    break;
                case '>':
                    sb.append("&gt;");
                    break;
                default:
                    sb.append(c);
            }
        }
        return sb.toString();
    }
}
