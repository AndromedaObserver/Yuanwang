package cn.yuanwang.eye;

public class ReleaseTest {
    public static void main(String[] args) {
        assert Release.matchesUpdate(10,11,"1.5.1.2","1.5.1.2");
        assert Release.matchesUpdate(11,12,"1.5.1.3","1.5.1.3");
        assert !Release.matchesUpdate(11,11,"1.5.1.2","1.5.1.2");
        assert !Release.matchesUpdate(11,10,"1.5.1.1","1.5.1.1");
        assert !Release.matchesUpdate(10,11,"1.5.1.3","1.5.1.2");
        assert !Release.matchesUpdate(10,11,null,"1.5.1.2");
        assert Release.validDownload(29139,29139,0x504b0304);
        assert Release.validDownload(-1,29139,0x504b0304);
        assert !Release.validDownload(29139,20000,0x504b0304);
        assert !Release.validDownload(-1,24594,0x3c68746d);
        assert Release.due(123,0);
        assert !Release.due(86400099L,100);
        assert Release.due(86400100L,100);
        assert Release.due(99,100);
        assert Release.url("example/Yuanwang").equals("https://github.com/example/Yuanwang/releases/latest/download/Yuanwang.apk");
        for (String bad : new String[]{"", "a/..", "a/b/c", "a/b?x", "https://example.org", "a@b/c"}) {
            try { Release.url(bad); throw new AssertionError(bad); }
            catch (IllegalArgumentException expected) {}
        }
        System.out.println("Release URL tests passed");
    }
}
