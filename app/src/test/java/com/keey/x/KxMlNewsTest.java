package com.keey.x;

import static org.junit.Assert.*;

import org.junit.Test;

public class KxMlNewsTest {
    @Test public void monthlyFinanceIsTranslated() {
        assertEquals("Keuangan September: pemasukan \u20ac40.5M, gaji \u20ac86.1M, operasional \u20ac3.6M (\u2212\u20ac49.2M)",
                KxMlNews.translate("finance-month",
                        "9 \u6708\u8d22\u52a1\uff1a\u8f6c\u64ad\u4e0e\u8d5e\u52a9 \u20ac40.5M\uff0c\u85aa\u8d44 \u20ac86.1M\uff0c\u8fd0\u8425 \u20ac3.6M\uff08\u2212\u20ac49.2M\uff09"));
    }

    @Test public void transferWindowIsTranslated() {
        assertEquals("Bursa transfer musim dingin dibuka", KxMlNews.translate("window", "\u51ac\u5b63\u8f6c\u4f1a\u7a97\u5f00\u542f"));
        assertEquals("Bursa transfer musim dingin ditutup", KxMlNews.translate("window", "\u51ac\u5b63\u8f6c\u4f1a\u7a97\u5173\u95ed"));
    }

    @Test public void bidsKeepLatinNamesAndFees() {
        assertEquals("Tawaran untuk Son Heung-Min ditolak: pemain tidak dijual",
                KxMlNews.translate("bid-rejected", "\u5965\u8428\u82cf\u7eb3 \u8868\u793a Son Heung-Min \u662f\u975e\u5356\u54c1\uff0c\u62d2\u7edd\u4e86\u62a5\u4ef7"));
        assertEquals("Biaya transfer \u20ac750.0M disepakati; lanjut negosiasi kontrak dengan Elkan Baggott",
                KxMlNews.translate("bid-agreed", "\u7c73\u5c14\u6c83\u5c14 \u540c\u610f\u8f6c\u4f1a\u8d39 \u20ac750.0M\uff0c\u53bb\u548c Elkan Baggott \u8c08\u4e2a\u4eba\u6761\u6b3e"));
        assertEquals("Transfer gagal: Elkan Baggott (skuad sudah penuh 30 pemain; jual sebagian dulu)",
                KxMlNews.translate("bid-failed", "\u8f6c\u4f1a\u5931\u8d25\uff1aElkan Baggott\uff08\u7403\u5458\u5df2\u6ee1 30 \u4eba\uff0c\u5148\u5356\u6389\u4e00\u4e9b\uff09"));
        assertEquals("Belletti memilih bergabung ke Everton B; dana transfer dilepas",
                KxMlNews.translate("terms-competition", "Belletti \u9009\u62e9\u52a0\u76df Everton B\uff0c\u6211\u4eec\u7684\u8f6c\u4f1a\u8d39\u5360\u7528\u5df2\u91ca\u653e"));
    }

    @Test public void youthDayIncludesWaitingCount() {
        assertEquals("Hari akademi musim dingin: 4 pemain muda baru; 4 menunggu kontrak",
                KxMlNews.translate("youth_day", "\u51ac\u7a97\u9752\u8bad\u65e5\uff1a4 \u540d\u65b0\u4eba\u6765\u5230\u9752\u8bad\u8425\uff0c\u53bb\u63ed\u6653\u5427\uff1b\u961f\u4f0d\u5df2\u6ee1\uff0c4 \u4eba\u7b49\u5f85\u7b7e\u7ea6"));
    }

    @Test public void unknownKindsAndPatternsAreNotGuessed() {
        assertNull(KxMlNews.translate("something-new", "\u672a\u77e5"));
        assertNull(KxMlNews.translate("bid-agreed", "format lain"));
        assertNull(KxMlNews.groupOf("month"));
        assertNull(KxMlNews.groupOf("europe"));
        assertEquals(KxMlNews.TRANSFER, KxMlNews.groupOf("bid-agreed"));
        assertEquals(KxMlNews.MONEY, KxMlNews.groupOf("finance-month"));
    }

    @Test public void resolvedClubNameIsUsedAndUnresolvedFallsBack() {
        String rej = "\u5965\u8428\u82cf\u7eb3 \u8868\u793a Son Heung-Min \u662f\u975e\u5356\u54c1\uff0c\u62d2\u7edd\u4e86\u62a5\u4ef7";
        String agr = "\u666e\u96f7\u65af\u987f \u540c\u610f\u8f6c\u4f1a\u8d39 \u20ac619.0M\uff0c\u53bb\u548c Belletti \u8c08\u4e2a\u4eba\u6761\u6b3e";
        KxMlNews.ClubResolver r = (kind, date, player, fee) ->
                "bid-rejected".equals(kind) && "Son Heung-Min".equals(player) && "2033-01-06".equals(date) ? "CA Osasuna"
                : "bid-agreed".equals(kind) && Math.abs(fee - 619.0) < 0.001 ? "Preston North End" : null;
        assertEquals("CA Osasuna menolak tawaran untuk Son Heung-Min: pemain tidak dijual",
                KxMlNews.translate("bid-rejected", rej, "2033-01-06", r));
        assertEquals("Preston North End menyetujui biaya transfer \u20ac619.0M; lanjut negosiasi kontrak dengan Belletti",
                KxMlNews.translate("bid-agreed", agr, "2033-01-07", r));
        assertEquals("Tawaran untuk Son Heung-Min ditolak: pemain tidak dijual",
                KxMlNews.translate("bid-rejected", rej, "2033-01-06", (k, d, p, f) -> null));
    }

    @Test public void feeParsingHandlesMillionsAndThousands() {
        assertEquals(619.0, KxMlNews.parseFee("\u20ac619.0M"), 0.0001);
        assertEquals(0.75, KxMlNews.parseFee("\u20ac750K"), 0.0001);
        assertEquals(-1, KxMlNews.parseFee("abc"), 0.0001);
        assertEquals(-1, KxMlNews.parseFee(null), 0.0001);
    }
}
