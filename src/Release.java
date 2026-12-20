package cn.yuanwang.eye;

final class Release {
    static boolean matchesUpdate(int installed,int downloaded,String offered,String actual){
        return downloaded>installed && offered!=null && offered.equals(actual);
    }
    static boolean validDownload(long expected,long size,int header) {
        return header==0x504b0304 && size>=4 && (expected<0 || size==expected);
    }
    static boolean due(long now,long last) {
        return last==0 || now<last || now-last>=86400000L;
    }
    static String url(String repo) {
        if (!repo.matches("[A-Za-z0-9][A-Za-z0-9-]{0,38}/[A-Za-z0-9_-][A-Za-z0-9._-]{0,99}"))
            throw new IllegalArgumentException("Expected GitHub owner/repository");
        return "https://github.com/" + repo + "/releases/latest/download/Yuanwang.apk";
    }
}
