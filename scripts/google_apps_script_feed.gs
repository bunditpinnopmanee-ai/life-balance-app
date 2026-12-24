/**
 * Google Apps Script ตัวอย่างสำหรับจัดการร้านฮิต กิจกรรม & สถานที่จัดงานรายสัปดาห์ผ่าน Google Sheets
 *
 * วิธีใช้งาน:
 * 1. สร้าง Google Sheet และตั้งชื่อแท็บว่า "Places"
 * 2. แถวที่ 1 ใส่หัวคอลัมน์ (คอลัมน์ A ถึง J):
 *    name | category | area | hours | highlight | map_query | active | venue | trending | trend_tag
 *
 *    - category เลือกจาก:
 *      อาหาร: buffet, hotel_buffet, rooftop, cafe, dinner
 *      กิจกรรม: event, workshop, volunteer, cruise
 *    - venue เลือกจาก:
 *      true_digital_cloud11, bitec, qsncc, ctw, paragon, seacon, lumpini, impact, other_venue
 *    - active และ trending ใส่ TRUE หรือ FALSE
 *
 * 3. ไปที่ Extensions -> Apps Script -> วางโค้ดนี้ -> Deploy -> New deployment -> Web app (Anyone)
 * 4. นำ Web App URL ไปวางในปุ่ม "ซิงก์ JSON" บนแท็บเที่ยว & อีเวนต์ในแอป หรือตั้งใน GitHub Secret WEEKLY_EVENTS_FEED_URL
 */
function doGet() {
  var ss = SpreadsheetApp.getActiveSpreadsheet();
  var sheet = ss.getSheetByName("Places") || ss.getSheets()[0];
  var rows = sheet.getDataRange().getValues();
  var places = [];

  for (var i = 1; i < rows.length; i++) {
    var row = rows[i];
    var name = String(row[0] || "").trim();
    var category = String(row[1] || "").trim().toLowerCase();
    var active = row[6] === undefined || row[6] === "" || row[6] === true || String(row[6]).toUpperCase() === "TRUE";

    if (!name || !category || !active) {
      continue;
    }

    var trendingCell = row.length > 8 ? row[8] : true;
    var isTrending = trendingCell === "" || trendingCell === true || String(trendingCell).toUpperCase() !== "FALSE";

    places.push({
      name: name,
      category: category,
      area: String(row[2] || "").trim(),
      hours: String(row[3] || "").trim(),
      highlight: String(row[4] || "").trim(),
      map_query: String(row[5] || name).trim(),
      venue: String((row.length > 7 ? row[7] : "") || "other_venue").trim().toLowerCase(),
      trending: isTrending,
      trend_tag: String((row.length > 9 ? row[9] : "") || "").trim()
    });
  }

  var tz = "Asia/Bangkok";
  var now = new Date();
  var end = new Date(now.getTime() + 6 * 24 * 60 * 60 * 1000);
  var startStr = Utilities.formatDate(now, tz, "yyyy-MM-dd");
  var endStr = Utilities.formatDate(end, tz, "yyyy-MM-dd");

  var payload = {
    meta: {
      updated_week: startStr + " ถึง " + endStr
    },
    discover_places: places
  };

  return ContentService
    .createTextOutput(JSON.stringify(payload))
    .setMimeType(ContentService.MimeType.JSON);
}
