package cn.yuanwang.eye;

final class Release {
    static boolean shouldOffer(int installed,int downloaded,int shown,boolean foreground,boolean manual){
        return foreground && downloaded>installed && (manual || downloaded!=shown);
    }
    static boolean needsInstallReport(int installed,String current,int code,String target){
        if(code>0)return installed<code;
        // Upgrades from 1.5.1.6 and earlier carry only the version name.
        if(target==null||current==null)return true;
        if(current.equals(target))return false;
        String[] a=current.split("[.]"),b=target.split("[.]");
        if(a.length!=4||b.length!=4)return true;
        try{
            for(int i=0;i<4;i++){
                int cmp=Integer.compare(Integer.parseInt(a[i]),Integer.parseInt(b[i]));
                if(cmp!=0)return cmp<0;
            }
            return false;
        }catch(NumberFormatException e){return true;}
    }
    static String legacyTarget(String detail){
        String prefix="目标版本 ";
        int end=detail.indexOf('\n');
        return detail.startsWith(prefix)&&end>prefix.length()?detail.substring(prefix.length(),end):null;
    }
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
