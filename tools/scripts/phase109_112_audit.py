from pathlib import Path
import re, xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[2]
repo=(root/'app/src/main/java/com/keey/x/NativeTransferRepository.java').read_text()
activity=(root/'app/src/main/java/com/keey/x/MainActivity.java').read_text()
tests=(root/'app/src/test/java/com/keey/x/NativeTransferRepositoryTest.java').read_text()
checks={
 'sale API validates positive finite fee': 'transferFee <= 0' in repo and '!Double.isFinite(transferFee)' in repo,
 'sale uses player_sale transaction kind': '"player_sale", sellingClubId' in repo,
 'latest ownership is revalidated': 'fromId != expectedSellerClubId.longValue()' in repo,
 'world club budget and payroll are committed': 'toClub.put("budget"' in repo and 'fromClub.put("budget"' in repo and 'toClub.put("payroll"' in repo,
 'squad card removal is part of commit': 'removeCardFromSquads(tables, card)' in repo,
 'history and transfer window counters are committed': 'incrementWindowCount(nextWindow, "buys"' in repo and 'nextLog.put(entry)' in repo,
 'sale dialog rejects blank and nonpositive fee': 'Harga jual wajib diisi.' in activity and 'Harga jual harus lebih dari 0.' in activity,
 'encrypted sale round-trip test covers squad and counters': 'saleContractAndClubPayrollSurviveEncryptedXsaveRoundTrip' in tests and 'match.getInt("captain")' in tests and 'getJSONObject("sells").getInt("9")' in tests,
 'finance boundary regression test exists': 'saleLeavesUnverifiedFinanceLedgerUntouched' in tests,
 'phase 109–112 documentation exists': (root/'docs/phases/PHASE109_112_TRANSFER_XSAVE_REGRESSION.md').exists(),
}
manifest=root/'app/src/main/AndroidManifest.xml'
if manifest.exists():
    ET.parse(manifest)
    checks['Android manifest XML parses']=True
else: checks['Android manifest XML present']=False
for name,ok in checks.items(): print(('PASS' if ok else 'FAIL')+'  '+name)
if not all(checks.values()): raise SystemExit(1)
