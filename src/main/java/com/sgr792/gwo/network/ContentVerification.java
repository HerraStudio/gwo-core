package com.sgr792.gwo.network;

/** Failed manifest calculations are never identities, even when both peers failed alike. */
final class ContentVerification {
    enum Result { VERIFIED, SERVER_UNAVAILABLE, CLIENT_INVALID, MISMATCH }

    private ContentVerification() {}

    static Result evaluate(String server, String client) {
        if (!validDigest(server)) return Result.SERVER_UNAVAILABLE;
        if (!validDigest(client)) return Result.CLIENT_INVALID;
        return server.equalsIgnoreCase(client) ? Result.VERIFIED : Result.MISMATCH;
    }

    static boolean validDigest(String digest) {
        if (digest == null || digest.length() != 64) return false;
        for (int i = 0; i < digest.length(); i++) {
            char ch = digest.charAt(i);
            if (!(ch >= '0' && ch <= '9' || ch >= 'a' && ch <= 'f' || ch >= 'A' && ch <= 'F')) return false;
        }
        return true;
    }

    static String logDigest(String digest) {
        return validDigest(digest) ? digest : "<invalid>";
    }

    static String failureTranslationKey(Result result, String server, String client, boolean dedicated) {
        if (result == Result.MISMATCH) return "disconnect.gwo.content.mismatch";
        String side = result == Result.SERVER_UNAVAILABLE ? (dedicated ? "server" : "local") : "client";
        String failure = result == Result.SERVER_UNAVAILABLE ? server : client;
        String kind = "manifest-config-error".equals(failure) ? "config"
                : "manifest-protected-error".equals(failure) ? "protected" : "unavailable";
        return "disconnect.gwo.content." + side + "." + kind;
    }
}
