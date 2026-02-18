// ============================================================
// COMPLETE GOOGLE APPS SCRIPT - CHARITY MEAL TRACKING
// Version: 3.0 - Sprint G1 Guest System
// Last Updated: February 7, 2026
// ============================================================
// FILE: Code.gs (paste Part 1 + Part 2 together)
// ============================================================
// ============================================================
// CONFIGURATION
// ============================================================
const SHEET_NAME = "MemebersList";
const GROUPS_SHEET_NAME = "Groups";
const GUEST_PHONE_SHEET_NAME = "GuestPhones";
const HEADERS = {
  ID: 1, NAME: 2, COUNT: 3, NATIONAL_ID: 4, ID_CARD_IMAGE: 5,
  PHONE_NUMBER: 6, JOB: 7, IMAGE_URL: 8, GROUP_ID: 9, GROUP_NAME: 10,
  ADDED_BY: 11, ADDED_BY_NAME: 12, ADDED_AT: 13,
  UPDATED_BY: 14, UPDATED_BY_NAME: 15, UPDATED_AT: 16,
  BRANCH_ID: 17, BRANCH_NAME: 18
};
const GROUP_HEADERS = {
  GROUP_ID: 1, GROUP_NAME: 2, TOTAL_MEALS: 3, CREATED_AT: 4
};
const ATTENDANCE_COLS = {
  ID: 1, NAME: 2, COUNT: 3, LOGIN_TIME: 4, CONSUMPTION_TIME: 5,
  COLLECTED_BY_ID: 6, COLLECTED_BY_NAME: 7,
  LOGGED_BY_STAFF_ID: 8, LOGGED_BY_STAFF_NAME: 9,
  LOGGED_AT_BRANCH_ID: 10, LOGGED_AT_BRANCH_NAME: 11,
  CONSUMED_BY_STAFF_ID: 12, CONSUMED_BY_STAFF_NAME: 13,
  CONSUMED_AT_BRANCH_ID: 14, CONSUMED_AT_BRANCH_NAME: 15,
  USER_HOME_BRANCH_ID: 16, IS_HOME_BRANCH: 17,
  IS_HOME_FOR_CONSUMPTION: 18,
  TYPE: 19
};
const GUEST_PHONE_HEADERS = {
  PHONE: 1, NAME: 2, TOTAL_VISITS: 3, TOTAL_MEALS: 4,
  LAST_DATE: 5, LAST_BRANCH: 6, LAST_BRANCH_ID: 7,
  LAST_STAFF: 8, LAST_STAFF_ID: 9, PROMOTED: 10
};
const LAST_ID_KEY = "LAST_USER_ID";
const LAST_GROUP_ID_KEY = "LAST_GROUP_ID";
// ============================================================
// PHONE NUMBER FIX
// ============================================================
function setPhoneValue(sheet, row, col, phone) {
  if (!phone || phone === "" || phone === "null" || phone === "undefined") {
    sheet.getRange(row, col).setValue("");
    return;
  }
  var phoneStr = String(phone).trim();
  sheet.getRange(row, col).setNumberFormat('@');
  sheet.getRange(row, col).setValue(phoneStr);
}
function cleanPhoneFromCell(value) {
  if (!value && value !== 0) return "";
  var str = String(value).trim();
  if (/^\d{10}$/.test(str) && !str.startsWith("0")) return "0" + str;
  return str;
}
// ============================================================
// HELPERS
// ============================================================
function getTodaySheetName() {
  var now = new Date();
  var months = ["Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sep","Oct","Nov","Dec"];
  return String(now.getDate()).padStart(2,'0') + months[now.getMonth()] + now.getFullYear();
}
function findTodayAttendanceSheet() {
  var ss = SpreadsheetApp.getActiveSpreadsheet();
  var todayName = getTodaySheetName();
  var sheet = ss.getSheetByName(todayName);
  if (sheet) return sheet;
  var now = new Date();
  var d = String(now.getDate()).padStart(2,'0');
  var m = String(now.getMonth()+1).padStart(2,'0');
  var y = now.getFullYear();
  var patterns = [todayName, d+"-"+m+"-"+y, d+"/"+m+"/"+y, y+"-"+m+"-"+d];
  var sheets = ss.getSheets();
  for (var s of sheets) {
    for (var p of patterns) {
      if (s.getName() === p || s.getName().startsWith(p)) return s;
    }
  }
  return null;
}
function getOrCreateTodayAttendanceSheet() {
  var ss = SpreadsheetApp.getActiveSpreadsheet();
  var todayName = getTodaySheetName();
  var sheet = findTodayAttendanceSheet();
  if (!sheet) {
    sheet = ss.insertSheet(todayName);
    var headers = [
      "ID","Name","Count","Login Time","Consumption Time",
      "Collected By ID","Collected By Name",
      "Logged By Staff ID","Logged By Staff Name","Logged At Branch ID","Logged At Branch Name",
      "Consumed By Staff ID","Consumed By Staff Name","Consumed At Branch ID","Consumed At Branch Name",
      "User Home Branch ID","Is Home Branch","Is Home Consumption",
      "Type"
    ];
    sheet.getRange(1,1,1,headers.length).setValues([headers]);
    sheet.getRange(1,1,1,headers.length).setFontWeight("bold");
    sheet.setFrozenRows(1);
  } else {
    var lastCol = sheet.getLastColumn();
    if (lastCol < 18) sheet.getRange(1,18).setValue("Is Home Consumption");
    if (lastCol < 19) sheet.getRange(1,19).setValue("Type");
  }
  return sheet;
}
function ensureTypeColumn(sheet) {
  if (sheet.getLastColumn() < 19) sheet.getRange(1,19).setValue("Type");
}
function createJsonResponse(data) {
  return ContentService.createTextOutput(JSON.stringify(data)).setMimeType(ContentService.MimeType.JSON);
}
function getCurrentTime() { return new Date().toISOString(); }
function getSheet(name) {
  var sheet = SpreadsheetApp.getActiveSpreadsheet().getSheetByName(name);
  if (!sheet) throw new Error("Sheet not found: " + name);
  return sheet;
}
function getNextId() {
  var props = PropertiesService.getScriptProperties();
  var lastId = parseInt(props.getProperty(LAST_ID_KEY)) || 0;
  lastId++;
  props.setProperty(LAST_ID_KEY, lastId.toString());
  return lastId;
}
function getNextGroupId() {
  var props = PropertiesService.getScriptProperties();
  var lastId = parseInt(props.getProperty(LAST_GROUP_ID_KEY)) || 0;
  lastId++;
  props.setProperty(LAST_GROUP_ID_KEY, lastId.toString());
  return lastId;
}
// ============================================================
// doGet
// ============================================================
function doGet(e) {
  try {
    var action = e.parameter.action;
    Logger.log("doGet: " + action);
    switch(action) {
      case "GetUsers": case "getBeneficiaries": return handleGetUsers();
      case "GetUser": return handleGetUser(e.parameter.id);
      case "UpdateUserPhotos": return createJsonResponse(updateUserPhotos(e.parameter.userId, e.parameter.profilePhotoUrl, e.parameter.idCardPhotoUrl, e.parameter.fullCode));
      case "DeleteUser": return createJsonResponse(handleDeleteUser(parseInt(e.parameter.userId)));
      case "DeleteUserByCode": return createJsonResponse(deleteUserByFullCode(e.parameter.fullCode));
      case "GetGroups": return handleGetGroups();
      case "GetGroup": return handleGetGroup(e.parameter.groupId);
      case "GetGroupMembers": return handleGetGroupMembers(e.parameter.groupId);
      case "CheckUserStatusToday": return createJsonResponse(checkUserStatusToday(parseInt(e.parameter.userId)));
      case "CheckUserStatusByFullCode": return createJsonResponse(checkUserStatusByFullCode(e.parameter.fullCode));
      case "CheckMultipleUsersStatusToday":
        var ids = e.parameter.userIds ? e.parameter.userIds.split(",").map(function(id){return parseInt(id)}) : [];
        return createJsonResponse(checkMultipleUsersStatusToday(ids));
      case "CheckMultipleUsersStatusByFullCode":
        var codes = e.parameter.fullCodes ? e.parameter.fullCodes.split(",") : [];
        return createJsonResponse(checkMultipleUsersStatusByFullCode(codes));
      case "GetTodayStatsFromSheet": return createJsonResponse(getTodayStatsFromSheet());
      case "getAttendanceSheets": return createJsonResponse(getAttendanceSheets());
      case "migrateAttendanceSheet": return createJsonResponse(migrateAttendanceSheet(e.parameter.sheetName, e.parameter.oldPrefix, e.parameter.newPrefix));
      case "migrateAllAttendance": return createJsonResponse(migrateAllAttendance(e.parameter.oldPrefix, e.parameter.newPrefix));
      case "LoginUser":
        return createJsonResponse(loginUser(
          parseInt(e.parameter.userId), e.parameter.userName, parseInt(e.parameter.mealCount)||1,
          e.parameter.loginTime||getCurrentTime(), e.parameter.staffId||null, e.parameter.staffName||null,
          e.parameter.branchId||null, e.parameter.branchName||null,
          e.parameter.userHomeBranchId||null, e.parameter.fullCode||null));
      case "ConsumeUser":
        return createJsonResponse(consumeUser(
          parseInt(e.parameter.userId), e.parameter.userName, parseInt(e.parameter.mealCount)||1,
          e.parameter.consumptionTime||getCurrentTime(),
          e.parameter.collectedById ? parseInt(e.parameter.collectedById) : null,
          e.parameter.collectedByName||null, e.parameter.staffId||null, e.parameter.staffName||null,
          e.parameter.branchId||null, e.parameter.branchName||null,
          e.parameter.userHomeBranchId||null, e.parameter.fullCode||null, e.parameter.collectorFullCode||null));
      case "GroupConsumption": return createJsonResponse({error:"Use POST for GroupConsumption"});
      case "UpdateUserIdInAttendance":
        return createJsonResponse(updateUserIdInAttendance(parseInt(e.parameter.oldUserId), parseInt(e.parameter.newUserId), e.parameter.newUserName||null));
      case "UpdateUserByOldCode":
        return createJsonResponse(updateUserByOldCode({
          oldFullCode:e.parameter.oldFullCode, newFullCode:e.parameter.newFullCode,
          userName:e.parameter.userName, mealCount:e.parameter.mealCount?parseInt(e.parameter.mealCount):undefined,
          nationalId:e.parameter.nationalId, phoneNumber:e.parameter.phoneNumber, job:e.parameter.job,
          groupId:e.parameter.groupId?parseInt(e.parameter.groupId):undefined, groupName:e.parameter.groupName,
          branchId:e.parameter.branchId, branchName:e.parameter.branchName,
          profilePhotoUrl:e.parameter.profilePhotoUrl, idCardPhotoUrl:e.parameter.idCardPhotoUrl,
          updatedBy:e.parameter.updatedBy, updatedByName:e.parameter.updatedByName}));
      // Statistics
      case 'getStatistics': return createJsonResponse(getStatistics(e));
      case 'getStatisticsRange': return createJsonResponse(getStatisticsRange(e));
      case 'getBranchComparison': return createJsonResponse(getBranchComparison(e));
      case 'getStaffPerformance': return createJsonResponse(getStaffPerformance(e));
      case 'getGuestStats': return createJsonResponse(getGuestStatsForDateAPI(e));
      // Guest System
      case "AddGuest": return createJsonResponse(addGuest(e.parameter));
      case "CheckGuestPhone": return createJsonResponse(checkGuestPhone(e.parameter.phone));
      case "GetGuestPhones": return createJsonResponse(getGuestPhones(e.parameter.branchId||null));
      case "PromoteGuest": return createJsonResponse(promoteGuest(e.parameter));
      case "GetTodayGuests": return createJsonResponse(getTodayGuests(e.parameter.branchId||null, e.parameter.date||null));
      // Legacy
      case "GetTodayAttendance": return handleGetTodayAttendance(e.parameter.date);
      case "GetCrossBranchStats": return createJsonResponse(getCrossBranchStats());
      case "GetTodayStats": return handleGetTodayStats(e.parameter.date);
      case "CheckUserConsumed": return handleCheckUserConsumed(e.parameter.date, e.parameter.userId);
      default: return createJsonResponse({error:"Unknown action: "+action});
    }
  } catch(error) {
    Logger.log("Error in doGet: " + error.toString());
    return createJsonResponse({error:error.toString()});
  }
}
// ============================================================
// doPost
// ============================================================
function doPost(e) {
  try {
    var action = e.parameter.action;
    var data = JSON.parse(e.postData.contents);
    switch(action) {
      case "AddUsers": return handleAddUsers(data, e.parameter.date);
      case "UpdateUsers": return handleUpdateUsers(data, e.parameter.date);
      case "AddAttendanceLog": return handleAddAttendance(data, e.parameter.date);
      case "GroupConsumption": return createJsonResponse(handleGroupConsumption(data));
      case "AddGroup": return handleAddGroup(data);
      case "UpdateGroup": return handleUpdateGroup(data);
      case "DeleteGroup": return handleDeleteGroup(data);
      case "SyncGroups": return handleSyncGroups(data);
      case "AddMemberToGroup": return handleAddMemberToGroup(data);
      case "RemoveMemberFromGroup": return handleRemoveMemberFromGroup(data);
      case "SyncGroupMembers": return handleSyncGroupMembers(data);
      default: return createJsonResponse({error:"Unknown action: "+action});
    }
  } catch(error) {
    return createJsonResponse({error:error.toString()});
  }
}
// ============================================================
// LOGIN USER
// ============================================================
function loginUser(userId, userName, mealCount, loginTime, staffId, staffName, branchId, branchName, userHomeBranchId, fullCode) {
  try {
    var sheet = getOrCreateTodayAttendanceSheet();
    ensureTypeColumn(sheet);
    var data = sheet.getDataRange().getValues();
    var displayCode = fullCode ? String(fullCode).toUpperCase().trim() : String(userId);
    for (var i = 1; i < data.length; i++) {
      var rowCode = String(data[i][ATTENDANCE_COLS.ID-1]).toUpperCase().trim();
      if (rowCode === displayCode) {
        var existingLogin = data[i][ATTENDANCE_COLS.LOGIN_TIME-1] || "";
        if (existingLogin !== "") {
          return {success:false, error:"User already logged in today", hasLoggedIn:true, loginTime:existingLogin, fullCode:rowCode};
        }
        var rowNum = i + 1;
        sheet.getRange(rowNum, ATTENDANCE_COLS.ID).setValue(displayCode);
        sheet.getRange(rowNum, ATTENDANCE_COLS.LOGIN_TIME).setValue(loginTime);
        sheet.getRange(rowNum, ATTENDANCE_COLS.LOGGED_BY_STAFF_ID).setValue(staffId||"");
        sheet.getRange(rowNum, ATTENDANCE_COLS.LOGGED_BY_STAFF_NAME).setValue(staffName||"");
        sheet.getRange(rowNum, ATTENDANCE_COLS.LOGGED_AT_BRANCH_ID).setValue(branchId||"");
        sheet.getRange(rowNum, ATTENDANCE_COLS.LOGGED_AT_BRANCH_NAME).setValue(branchName||"");
        sheet.getRange(rowNum, ATTENDANCE_COLS.TYPE).setValue("member");
        return {success:true, odooId:userId, fullCode:displayCode, loginTime:loginTime, message:"Login time updated"};
      }
    }
    var isHomeBranch = !userHomeBranchId || userHomeBranchId === branchId;
    var newRow = new Array(19).fill("");
    newRow[0]=displayCode; newRow[1]=userName; newRow[2]=mealCount; newRow[3]=loginTime;
    newRow[7]=staffId||""; newRow[8]=staffName||""; newRow[9]=branchId||""; newRow[10]=branchName||"";
    newRow[15]=userHomeBranchId||""; newRow[16]=isHomeBranch?"TRUE":"FALSE";
    newRow[18]="member";
    sheet.appendRow(newRow);
    return {success:true, odooId:userId, fullCode:displayCode, loginTime:loginTime, isHomeBranch:isHomeBranch, message:"User logged in successfully"};
  } catch(e) {
    return {success:false, error:e.toString()};
  }
}
// ============================================================
// CONSUME USER
// ============================================================
function consumeUser(userId, userName, mealCount, consumptionTime, collectedById, collectedByName, staffId, staffName, branchId, branchName, userHomeBranchId, fullCode, collectorFullCode) {
  try {
    var sheet = getOrCreateTodayAttendanceSheet();
    ensureTypeColumn(sheet);
    var data = sheet.getDataRange().getValues();
    var displayCode = fullCode ? String(fullCode).toUpperCase().trim() : String(userId);
    var collectorDisplay = collectorFullCode ? String(collectorFullCode).toUpperCase().trim() : (collectedById ? String(collectedById) : displayCode);
    var isHomeForConsumption = !userHomeBranchId || userHomeBranchId === branchId;

    for (var i = 1; i < data.length; i++) {
      var rowCode = String(data[i][ATTENDANCE_COLS.ID-1]).toUpperCase().trim();
      if (rowCode === displayCode) {
        var existingConsume = data[i][ATTENDANCE_COLS.CONSUMPTION_TIME-1] || "";
        if (existingConsume !== "") {
          return {success:false, error:"User already consumed today", hasConsumed:true, consumptionTime:existingConsume, fullCode:rowCode};
        }
        var rowNum = i + 1;
        sheet.getRange(rowNum, ATTENDANCE_COLS.ID).setValue(displayCode);
        sheet.getRange(rowNum, ATTENDANCE_COLS.CONSUMPTION_TIME).setValue(consumptionTime);
        sheet.getRange(rowNum, ATTENDANCE_COLS.COLLECTED_BY_ID).setValue(collectorDisplay);
        sheet.getRange(rowNum, ATTENDANCE_COLS.COLLECTED_BY_NAME).setValue(collectedByName || (collectedById===userId||!collectedById?"Self":"Unknown"));
        sheet.getRange(rowNum, ATTENDANCE_COLS.CONSUMED_BY_STAFF_ID).setValue(staffId||"");
        sheet.getRange(rowNum, ATTENDANCE_COLS.CONSUMED_BY_STAFF_NAME).setValue(staffName||"");
        sheet.getRange(rowNum, ATTENDANCE_COLS.CONSUMED_AT_BRANCH_ID).setValue(branchId||"");
        sheet.getRange(rowNum, ATTENDANCE_COLS.CONSUMED_AT_BRANCH_NAME).setValue(branchName||"");
        sheet.getRange(rowNum, ATTENDANCE_COLS.IS_HOME_FOR_CONSUMPTION).setValue(isHomeForConsumption?"TRUE":"FALSE");
        sheet.getRange(rowNum, ATTENDANCE_COLS.TYPE).setValue("member");
        return {success:true, odooId:userId, fullCode:displayCode, consumptionTime:consumptionTime, isHomeForConsumption:isHomeForConsumption, message:"Consumption recorded"};
      }
    }
    // No existing row - auto-login
    var isHomeBranch = !userHomeBranchId || userHomeBranchId === branchId;
    var newRow = new Array(19).fill("");
    newRow[0]=displayCode; newRow[1]=userName; newRow[2]=mealCount;
    newRow[3]=consumptionTime; newRow[4]=consumptionTime;
    newRow[5]=collectorDisplay; newRow[6]=collectedByName||"Self";
    newRow[7]=staffId||""; newRow[8]=staffName||""; newRow[9]=branchId||""; newRow[10]=branchName||"";
    newRow[11]=staffId||""; newRow[12]=staffName||""; newRow[13]=branchId||""; newRow[14]=branchName||"";
    newRow[15]=userHomeBranchId||""; newRow[16]=isHomeBranch?"TRUE":"FALSE";
    newRow[17]=isHomeForConsumption?"TRUE":"FALSE"; newRow[18]="member";
    sheet.appendRow(newRow);
    return {success:true, odooId:userId, fullCode:displayCode, loginTime:consumptionTime, consumptionTime:consumptionTime, autoLogin:true, isHomeBranch:isHomeBranch, isHomeForConsumption:isHomeForConsumption, message:"Consumption recorded (auto-login)"};
  } catch(e) {
    return {success:false, error:e.toString()};
  }
}
// ============================================================
// GROUP CONSUMPTION
// ============================================================
function handleGroupConsumption(data) {
  try {
    var collectorId = parseInt(data.collectorId);
    var collectorName = data.collectorName || "Unknown";
    var collectorFC = data.collectorFullCode ? String(data.collectorFullCode).toUpperCase().trim() : String(collectorId);
    var consumptionTime = data.consumptionTime || getCurrentTime();
    var members = data.members || [];
    var staffId = data.staffId||""; var staffName = data.staffName||"";
    var branchId = data.branchId||""; var branchName = data.branchName||"";
    if (members.length === 0) return {success:false, error:"No members"};

    var sheet = getOrCreateTodayAttendanceSheet();
    ensureTypeColumn(sheet);
    var existingData = sheet.getDataRange().getValues();
    var existingRows = {};
    for (var i = 1; i < existingData.length; i++) {
      var rc = String(existingData[i][0]).toUpperCase().trim();
      if (rc) existingRows[rc] = {rowNum:i+1, data:existingData[i]};
    }
    var results = []; var totalMeals = 0;
    for (var m of members) {
      var mId = parseInt(m.userId); var mName = m.userName||"Unknown";
      var mMeals = parseInt(m.mealCount)||1;
      var mFC = m.fullCode ? String(m.fullCode).toUpperCase().trim() : String(mId);
      var mHome = m.userHomeBranchId||m.branchId||"";
      var isHomeCons = !mHome || mHome === branchId;
      var existing = existingRows[mFC];
      if (existing) {
        if ((existing.data[4]||"") !== "") { results.push({userId:mId,fullCode:mFC,success:false,error:"Already consumed",skipped:true}); continue; }
        var rn = existing.rowNum;
        sheet.getRange(rn,1).setValue(mFC);
        sheet.getRange(rn,5).setValue(consumptionTime);
        sheet.getRange(rn,6).setValue(collectorFC);
        sheet.getRange(rn,7).setValue(collectorId===mId?"Self":collectorName);
        sheet.getRange(rn,12).setValue(staffId); sheet.getRange(rn,13).setValue(staffName);
        sheet.getRange(rn,14).setValue(branchId); sheet.getRange(rn,15).setValue(branchName);
        sheet.getRange(rn,18).setValue(isHomeCons?"TRUE":"FALSE");
        sheet.getRange(rn,19).setValue("member");
        totalMeals += mMeals;
        results.push({userId:mId,fullCode:mFC,success:true,updated:true});
      } else {
        var isHomeB = !mHome || mHome === branchId;
        var nr = new Array(19).fill("");
        nr[0]=mFC; nr[1]=mName; nr[2]=mMeals; nr[3]=consumptionTime; nr[4]=consumptionTime;
        nr[5]=collectorFC; nr[6]=collectorId===mId?"Self":collectorName;
        nr[7]=staffId; nr[8]=staffName; nr[9]=branchId; nr[10]=branchName;
        nr[11]=staffId; nr[12]=staffName; nr[13]=branchId; nr[14]=branchName;
        nr[15]=mHome; nr[16]=isHomeB?"TRUE":"FALSE"; nr[17]=isHomeCons?"TRUE":"FALSE"; nr[18]="member";
        sheet.appendRow(nr);
        totalMeals += mMeals;
        results.push({userId:mId,fullCode:mFC,success:true,created:true});
      }
    }
    return {success:true, collectorId:collectorId, collectorFullCode:collectorFC, totalMealsConsumed:totalMeals, membersProcessed:results.length, results:results};
  } catch(e) {
    return {success:false, error:e.toString()};
  }
}
// ============================================================
// CHECK USER STATUS
// ============================================================
function checkUserStatusByFullCode(fullCode) {
  try {
    if (!fullCode || fullCode.trim()==="") return {hasLoggedIn:false, hasConsumed:false, error:"Empty fullCode"};
    var sheet = findTodayAttendanceSheet();
    if (!sheet) return {hasLoggedIn:false, hasConsumed:false, loginTime:null, consumptionTime:null, mealsConsumed:0, fullCode:fullCode, error:null};
    var data = sheet.getDataRange().getValues();
    var target = String(fullCode).toUpperCase().trim();
    for (var i = 1; i < data.length; i++) {
      var cell = String(data[i][0]).toUpperCase().trim();
      if (cell === target) {
        var lt = data[i][3]||""; var ct = data[i][4]||"";
        return {
          hasLoggedIn:lt!=="", hasConsumed:ct!=="", loginTime:lt||null, consumptionTime:ct||null,
          mealsConsumed:parseInt(data[i][2])||0, collectedById:data[i][5]||null, collectedByName:data[i][6]||null,
          fullCode:cell, isHomeBranch:data[i][16]==="TRUE"||data[i][16]===true,
          isHomeForConsumption:data[i][17]==="TRUE"||data[i][17]===true, foundAtRow:i+1, error:null
        };
      }
    }
    return {hasLoggedIn:false, hasConsumed:false, loginTime:null, consumptionTime:null, mealsConsumed:0, fullCode:fullCode, error:null};
  } catch(e) {
    return {hasLoggedIn:false, hasConsumed:false, fullCode:fullCode, error:e.toString()};
  }
}
function checkMultipleUsersStatusByFullCode(fullCodes) {
  try {
    var results = {};
    for (var c of fullCodes) { var nc = String(c).toUpperCase().trim(); results[nc]={hasLoggedIn:false,hasConsumed:false,loginTime:null,consumptionTime:null,mealsConsumed:0,fullCode:nc}; }
    var sheet = findTodayAttendanceSheet();
    if (!sheet) return {results:results, error:null};
    var data = sheet.getDataRange().getValues();
    var targets = new Set(fullCodes.map(function(c){return String(c).toUpperCase().trim()}));
    for (var i = 1; i < data.length; i++) {
      var cell = String(data[i][0]).toUpperCase().trim();
      if (targets.has(cell)) {
        var lt = data[i][3]||""; var ct = data[i][4]||"";
        results[cell] = {hasLoggedIn:lt!=="", hasConsumed:ct!=="", loginTime:lt||null, consumptionTime:ct||null, mealsConsumed:parseInt(data[i][2])||0, collectedById:data[i][5]||null, collectedByName:data[i][6]||null, fullCode:cell};
      }
    }
    return {results:results, error:null};
  } catch(e) { return {results:{}, error:e.toString()}; }
}
function checkUserStatusToday(userId) {
  try {
    var sheet = findTodayAttendanceSheet();
    if (!sheet) return {hasLoggedIn:false, hasConsumed:false, loginTime:null, consumptionTime:null, mealsConsumed:0, error:null};
    var data = sheet.getDataRange().getValues();
    var targetStr = String(userId).toUpperCase().trim();
    for (var i = 1; i < data.length; i++) {
      var cell = String(data[i][0]).toUpperCase().trim();
      var numMatch = cell.match(/\d+$/);
      var rowNum = numMatch ? parseInt(numMatch[0]) : 0;
      if (cell === targetStr || rowNum === parseInt(userId)) {
        var lt = data[i][3]||""; var ct = data[i][4]||"";
        return {hasLoggedIn:lt!=="", hasConsumed:ct!=="", loginTime:lt||null, consumptionTime:ct||null, mealsConsumed:parseInt(data[i][2])||0, collectedById:data[i][5]||null, collectedByName:data[i][6]||null, fullCode:cell, error:null};
      }
    }
    return {hasLoggedIn:false, hasConsumed:false, loginTime:null, consumptionTime:null, mealsConsumed:0, error:null};
  } catch(e) { return {hasLoggedIn:false, hasConsumed:false, error:e.toString()}; }
}
function checkMultipleUsersStatusToday(userIds) {
  try {
    var results = {};
    for (var id of userIds) results[id] = {hasLoggedIn:false, hasConsumed:false, loginTime:null, consumptionTime:null, mealsConsumed:0};
    var sheet = findTodayAttendanceSheet();
    if (!sheet) return {results:results, error:null};
    var data = sheet.getDataRange().getValues();
    for (var i = 1; i < data.length; i++) {
      var cell = String(data[i][0]).toUpperCase().trim();
      var numMatch = cell.match(/\d+/);
      var rowNum = numMatch ? parseInt(numMatch[0]) : 0;
      for (var uid of userIds) {
        if (rowNum === parseInt(uid) || cell === String(uid)) {
          var lt = data[i][3]||""; var ct = data[i][4]||"";
          results[uid] = {hasLoggedIn:lt!=="", hasConsumed:ct!=="", loginTime:lt||null, consumptionTime:ct||null, mealsConsumed:parseInt(data[i][2])||0, collectedById:data[i][5]||null, collectedByName:data[i][6]||null, fullCode:cell};
          break;
        }
      }
    }
    return {results:results, error:null};
  } catch(e) { return {results:{}, error:e.toString()}; }
}
// ============================================================
// TODAY STATS (with guest counts)
// ============================================================
function getTodayStatsFromSheet() {
  try {
    var sheet = findTodayAttendanceSheet();
    var todayName = getTodaySheetName();
    if (!sheet) return {date:todayName, loggedInMembers:0, loggedInMeals:0, consumedMembers:0, consumedMeals:0, guestCount:0, guestMeals:0, error:null};
    var data = sheet.getDataRange().getValues();
    var lm=0,lml=0,cm=0,cml=0,gc=0,gml=0;
    var hasType = data.length>0 && data[0].length>=19;
    for (var i = 1; i < data.length; i++) {
      var row = data[i];
      if (!row[0] && row[0]!==0) continue;
      var meals = parseInt(row[2])||0;
      var lt = row[3]||""; var ct = row[4]||"";
      var isGuest = false;
      if (hasType) { var tv = String(row[18]||"").toLowerCase().trim(); if (tv==="guest") isGuest=true; }
      if (!isGuest) { var nid = parseInt(row[0]); if (!isNaN(nid) && nid<0) isGuest=true; }
      if (isGuest) { gc++; gml+=meals; continue; }
      if (lt!=="") { lm++; lml+=meals; }
      if (ct!=="") { cm++; cml+=meals; }
    }
    return {date:todayName, loggedInMembers:lm, loggedInMeals:lml, consumedMembers:cm, consumedMeals:cml, guestCount:gc, guestMeals:gml, error:null};
  } catch(e) {
    return {date:getTodaySheetName(), loggedInMembers:0, loggedInMeals:0, consumedMembers:0, consumedMeals:0, guestCount:0, guestMeals:0, error:e.toString()};
  }
}
// ============================================================
// Code.gs PART 2 -- paste right after Part 1
// ============================================================
// ============================================================
// USER CRUD
// ============================================================
function handleGetUsers() {
  var sheet = getSheet(SHEET_NAME);
  var data = sheet.getDataRange().getValues();
  var users = [];
  for (var i = 1; i < data.length; i++) {
    var row = data[i];
    if (!row[HEADERS.NAME-1] || String(row[HEADERS.NAME-1]).trim()==="") continue;
    var rawId = row[HEADERS.ID-1]; if (!rawId) continue;
    var idStr = String(rawId); var numericId = 0; var fullCode = idStr;
    var nm = idStr.match(/\d+/); if (nm) numericId = parseInt(nm[0]);
    var gid = null; var rg = row[HEADERS.GROUP_ID-1];
    if (rg!==null && rg!==undefined && rg!=="") { gid=parseInt(rg); if (isNaN(gid)) gid=null; }
    users.push({
      id:numericId, fullCode:fullCode, name:row[1]||"", count:parseInt(row[2])||1,
      nationalId:String(row[3]||""), phoneNumber:cleanPhoneFromCell(row[5]),
      job:row[6]||"", image:row[7]||"", idCardImage:row[4]||"",
      groupId:gid, groupName:row[9]||null, branchId:row[16]||"", branchName:row[17]||""
    });
  }
  return createJsonResponse({success:true, data:users, count:users.length});
}
function handleGetUser(id) {
  var sheet = getSheet(SHEET_NAME);
  var data = sheet.getDataRange().getValues();
  var tid = parseInt(id);
  for (var i = 1; i < data.length; i++) {
    if (parseInt(data[i][0]) === tid) {
      return createJsonResponse({
        id:tid, name:data[i][1]||"", count:parseInt(data[i][2])||1,
        nationalId:String(data[i][3]||""), idCardImage:data[i][4]||"",
        phoneNumber:cleanPhoneFromCell(data[i][5]), job:data[i][6]||"",
        image:data[i][7]||"", groupId:parseInt(data[i][8])||null, groupName:data[i][9]||null
      });
    }
  }
  return createJsonResponse({error:"User not found"});
}
function updateUserPhotos(userId, profilePhotoUrl, idCardPhotoUrl, fullCode) {
  try {
    var sheet = getSheet(SHEET_NAME);
    var data = sheet.getDataRange().getValues();
    var tid = parseInt(userId);
    var tfc = fullCode ? String(fullCode).toUpperCase().trim() : null;
    for (var i = 1; i < data.length; i++) {
      var cv = String(data[i][0]).trim();
      if (tfc && cv.toUpperCase() === tfc) return updatePhotoRow(sheet,i,cv,profilePhotoUrl,idCardPhotoUrl);
      var nm = cv.match(/\d+/);
      if (nm && parseInt(nm[0]) === tid) return updatePhotoRow(sheet,i,cv,profilePhotoUrl,idCardPhotoUrl);
      if (!isNaN(parseInt(cv)) && parseInt(cv) === tid) return updatePhotoRow(sheet,i,cv,profilePhotoUrl,idCardPhotoUrl);
    }
    return {status:"ERROR", error:"User not found: "+userId};
  } catch(e) { return {status:"ERROR", error:e.toString()}; }
}
function updatePhotoRow(sheet,rowIndex,fullCode,profilePhotoUrl,idCardPhotoUrl) {
  var rn = rowIndex+1;
  if (profilePhotoUrl && profilePhotoUrl!=="null" && profilePhotoUrl!=="" && profilePhotoUrl!=="undefined") sheet.getRange(rn,HEADERS.IMAGE_URL).setValue(profilePhotoUrl);
  if (idCardPhotoUrl && idCardPhotoUrl!=="null" && idCardPhotoUrl!=="" && idCardPhotoUrl!=="undefined") sheet.getRange(rn,HEADERS.ID_CARD_IMAGE).setValue(idCardPhotoUrl);
  return {status:"SUCCESS", fullCode:fullCode, row:rn};
}
function handleDeleteUser(userId) {
  try {
    var sheet = getSheet(SHEET_NAME); var data = sheet.getDataRange().getValues();
    var tid = parseInt(userId); var tstr = String(userId);
    for (var i = 1; i < data.length; i++) {
      var cv = String(data[i][0]).trim();
      var nm = cv.match(/\d+/); var rnid = nm?parseInt(nm[0]):0;
      if (cv===tstr || rnid===tid || cv.toUpperCase()===tstr.toUpperCase()) {
        sheet.deleteRow(i+1);
        return {success:true, message:"User deleted", userId:userId, deletedCode:cv, deletedRow:i+1};
      }
    }
    return {success:false, error:"User not found: "+userId};
  } catch(e) { return {success:false, error:e.toString()}; }
}
function deleteUserByFullCode(fullCode) {
  try {
    var sheet = getSheet(SHEET_NAME); var data = sheet.getDataRange().getValues();
    var tc = String(fullCode).toUpperCase().trim();
    for (var i = 1; i < data.length; i++) {
      if (String(data[i][0]).toUpperCase().trim() === tc) {
        sheet.deleteRow(i+1);
        return {success:true, message:"User deleted", fullCode:fullCode, deletedRow:i+1};
      }
    }
    return {success:false, error:"Not found: "+fullCode};
  } catch(e) { return {success:false, error:e.toString()}; }
}
function updateUserByOldCode(params) {
  try {
    var sheet = getSheet(SHEET_NAME); var data = sheet.getDataRange().getValues();
    var oldCode = String(params.oldFullCode).toUpperCase().trim();
    for (var i = 1; i < data.length; i++) {
      var cv = String(data[i][0]).toUpperCase().trim();
      var nm1 = cv.match(/\d+/); var rn1 = nm1?parseInt(nm1[0]):0;
      var nm2 = oldCode.match(/\d+/); var rn2 = nm2?parseInt(nm2[0]):0;
      if (cv===oldCode || (rn1===rn2 && rn2>0)) {
        var rn = i+1;
        if (params.newFullCode) sheet.getRange(rn,HEADERS.ID).setValue(params.newFullCode);
        if (params.userName!==undefined) sheet.getRange(rn,HEADERS.NAME).setValue(params.userName);
        if (params.mealCount!==undefined) sheet.getRange(rn,HEADERS.COUNT).setValue(params.mealCount);
        if (params.nationalId!==undefined) sheet.getRange(rn,HEADERS.NATIONAL_ID).setValue(params.nationalId||"");
        if (params.phoneNumber!==undefined) setPhoneValue(sheet,rn,HEADERS.PHONE_NUMBER,params.phoneNumber||"");
        if (params.job!==undefined) sheet.getRange(rn,HEADERS.JOB).setValue(params.job||"");
        if (params.groupId!==undefined) sheet.getRange(rn,HEADERS.GROUP_ID).setValue(params.groupId||"");
        if (params.groupName!==undefined) sheet.getRange(rn,HEADERS.GROUP_NAME).setValue(params.groupName||"");
        if (params.profilePhotoUrl!==undefined) sheet.getRange(rn,HEADERS.IMAGE_URL).setValue(params.profilePhotoUrl||"");
        if (params.idCardPhotoUrl!==undefined) sheet.getRange(rn,HEADERS.ID_CARD_IMAGE).setValue(params.idCardPhotoUrl||"");
        if (params.branchId!==undefined) sheet.getRange(rn,HEADERS.BRANCH_ID).setValue(params.branchId||"");
        if (params.branchName!==undefined) sheet.getRange(rn,HEADERS.BRANCH_NAME).setValue(params.branchName||"");
        if (params.updatedBy!==undefined) sheet.getRange(rn,HEADERS.UPDATED_BY).setValue(params.updatedBy||"");
        if (params.updatedByName!==undefined) sheet.getRange(rn,HEADERS.UPDATED_BY_NAME).setValue(params.updatedByName||"");
        sheet.getRange(rn,HEADERS.UPDATED_AT).setValue(new Date().toISOString());
        return {success:true, message:"Updated", oldFullCode:params.oldFullCode, newFullCode:params.newFullCode||params.oldFullCode, updatedRow:rn};
      }
    }
    return {success:false, error:"Not found: "+params.oldFullCode};
  } catch(e) { return {success:false, error:e.toString()}; }
}
function updateUserIdInAttendance(oldUserId, newUserId, newUserName) {
  try {
    var sheet = findTodayAttendanceSheet();
    if (!sheet) return {success:true, message:"No sheet", updated:false};
    var data = sheet.getDataRange().getValues(); var cnt = 0;
    for (var i = 1; i < data.length; i++) {
      if (parseInt(data[i][0])===oldUserId) { sheet.getRange(i+1,1).setValue(newUserId); if (newUserName) sheet.getRange(i+1,2).setValue(newUserName); cnt++; }
      if (parseInt(data[i][5])===oldUserId) { sheet.getRange(i+1,6).setValue(newUserId); if (newUserName) sheet.getRange(i+1,7).setValue(newUserName); }
    }
    return {success:true, oldUserId:oldUserId, newUserId:newUserId, updatedRows:cnt};
  } catch(e) { return {success:false, error:e.toString()}; }
}
// ============================================================
// ADD / UPDATE USERS
// ============================================================
function handleAddUsers(data, date) {
  var sheet = getSheet(SHEET_NAME); var users = data.users||[];
  if (users.length===0) return createJsonResponse({status:"ERROR", error:"NO_USERS_PROVIDED"});
  var added = [];
  for (var u of users) {
    var uid = u.id||getNextId();
    var pp = u.image||u.photoURL||""; var ip = u.idCardImage||u.idCardPhotoURL||"";
    var nr = new Array(18).fill("");
    nr[0]=u.fullCode||uid.toString(); nr[1]=u.name||""; nr[2]=u.count||1;
    nr[3]=u.nationalId||""; nr[4]=ip; nr[5]=u.phoneNumber||""; nr[6]=u.job||""; nr[7]=pp;
    nr[8]=u.groupId||""; nr[9]=u.groupName||"";
    nr[10]=u.addedBy||""; nr[11]=u.addedByName||""; nr[12]=u.addedAt||"";
    nr[13]=u.updatedBy||""; nr[14]=u.updatedByName||""; nr[15]=u.updatedAt||"";
    nr[16]=u.branchId||""; nr[17]=u.branchName||"";
    sheet.appendRow(nr);
    if (u.phoneNumber) setPhoneValue(sheet, sheet.getLastRow(), HEADERS.PHONE_NUMBER, u.phoneNumber);
    added.push({id:uid, name:u.name, fullCode:u.fullCode});
  }
  return createJsonResponse({status:"SUCCESS", addedUsers:added});
}
function handleUpdateUsers(data, date) {
  var sheet = getSheet(SHEET_NAME); var sd = sheet.getDataRange().getValues();
  var users = data.users||[]; var cnt = 0;
  for (var u of users) {
    var tid = parseInt(u.id); var tfc = u.fullCode?u.fullCode.toString().toUpperCase().trim():null;
    if (!tid || isNaN(tid)) continue;
    for (var i = 1; i < sd.length; i++) {
      var cv = sd[i][0].toString().toUpperCase().trim();
      var rid = parseInt(cv.replace(/[^0-9]/g,''));
      if ((tfc && cv===tfc) || rid===tid || cv===String(tid)) {
        var rn = i+1;
        if (tfc) sheet.getRange(rn,HEADERS.ID).setValue(tfc);
        if (u.name!==undefined) sheet.getRange(rn,HEADERS.NAME).setValue(u.name);
        if (u.count!==undefined) sheet.getRange(rn,HEADERS.COUNT).setValue(u.count);
        if (u.nationalId!==undefined) sheet.getRange(rn,HEADERS.NATIONAL_ID).setValue(u.nationalId);
        if (u.phoneNumber!==undefined) setPhoneValue(sheet,rn,HEADERS.PHONE_NUMBER,u.phoneNumber);
        if (u.job!==undefined) sheet.getRange(rn,HEADERS.JOB).setValue(u.job);
        var pp = u.image||u.photoURL; var ip = u.idCardImage||u.idCardPhotoURL;
        if (pp && pp!=="") sheet.getRange(rn,HEADERS.IMAGE_URL).setValue(pp);
        if (ip && ip!=="") sheet.getRange(rn,HEADERS.ID_CARD_IMAGE).setValue(ip);
        if (u.groupId!==undefined) sheet.getRange(rn,HEADERS.GROUP_ID).setValue(u.groupId);
        if (u.groupName!==undefined) sheet.getRange(rn,HEADERS.GROUP_NAME).setValue(u.groupName);
        if (u.addedBy!==undefined) sheet.getRange(rn,HEADERS.ADDED_BY).setValue(u.addedBy);
        if (u.addedByName!==undefined) sheet.getRange(rn,HEADERS.ADDED_BY_NAME).setValue(u.addedByName);
        if (u.addedAt!==undefined) sheet.getRange(rn,HEADERS.ADDED_AT).setValue(u.addedAt);
        if (u.updatedBy!==undefined) sheet.getRange(rn,HEADERS.UPDATED_BY).setValue(u.updatedBy);
        if (u.updatedByName!==undefined) sheet.getRange(rn,HEADERS.UPDATED_BY_NAME).setValue(u.updatedByName);
        if (u.updatedAt!==undefined) sheet.getRange(rn,HEADERS.UPDATED_AT).setValue(u.updatedAt);
        if (u.branchId!==undefined) sheet.getRange(rn,HEADERS.BRANCH_ID).setValue(u.branchId);
        if (u.branchName!==undefined) sheet.getRange(rn,HEADERS.BRANCH_NAME).setValue(u.branchName);
        cnt++; break;
      }
    }
  }
  return createJsonResponse({status:"SUCCESS", updatedCount:cnt});
}
function handleAddAttendance(data, date) {
  var records = data.attendanceRecords||[];
  if (records.length===0) return ContentService.createTextOutput("NO_RECORDS_PROVIDED");
  var sheet = getOrCreateTodayAttendanceSheet();
  for (var r of records) {
    var ed = sheet.getDataRange().getValues(); var found = false;
    for (var i = 1; i < ed.length; i++) {
      if (parseInt(ed[i][0])===parseInt(r.id)) {
        var rn = i+1;
        if (r.name) sheet.getRange(rn,2).setValue(r.name);
        if (r.count) sheet.getRange(rn,3).setValue(r.count);
        if (r.loginTime) sheet.getRange(rn,4).setValue(r.loginTime);
        if (r.consumptionTime) sheet.getRange(rn,5).setValue(r.consumptionTime);
        found = true; break;
      }
    }
    if (!found) sheet.appendRow([r.id,r.name||"",r.count||1,r.loginTime||"",r.consumptionTime||"","",""]);
  }
  return ContentService.createTextOutput("SUCCESS");
}
// ============================================================
// GROUPS
// ============================================================
function getOrCreateGroupsSheet() {
  var ss = SpreadsheetApp.getActiveSpreadsheet();
  var sheet = ss.getSheetByName(GROUPS_SHEET_NAME);
  if (!sheet) {
    sheet = ss.insertSheet(GROUPS_SHEET_NAME);
    sheet.appendRow(["رقم المجموعة","اسم المجموعة","إجمالي الوجبات","تاريخ الإنشاء"]);
    sheet.getRange(1,1,1,4).setFontWeight("bold");
  }
  return sheet;
}
function handleGetGroups() {
  var sheet = getOrCreateGroupsSheet(); var data = sheet.getDataRange().getValues(); var groups = [];
  for (var i = 1; i < data.length; i++) {
    var r = data[i]; if (!r[1]) continue;
    var gid = parseInt(r[0]); if (!gid || isNaN(gid)) continue;
    groups.push({groupId:gid, name:r[1]||"", totalMeals:parseInt(r[2])||0, createdAt:r[3]||""});
  }
  return createJsonResponse({groups:groups});
}
function handleGetGroup(groupId) {
  var sheet = getOrCreateGroupsSheet(); var data = sheet.getDataRange().getValues();
  var tid = parseInt(groupId);
  for (var i = 1; i < data.length; i++) {
    if (parseInt(data[i][0])===tid) return createJsonResponse({groupId:tid, name:data[i][1]||"", totalMeals:parseInt(data[i][2])||0, createdAt:data[i][3]||""});
  }
  return createJsonResponse({error:"Group not found"});
}
function handleGetGroupMembers(groupId) {
  var sheet = getSheet(SHEET_NAME); var data = sheet.getDataRange().getValues();
  var tid = parseInt(groupId); var members = [];
  for (var i = 1; i < data.length; i++) {
    if (parseInt(data[i][8])===tid) {
      members.push({id:parseInt(data[i][0]), name:data[i][1]||"", count:parseInt(data[i][2])||1, nationalId:String(data[i][3]||""), idCardImage:data[i][4]||"", phoneNumber:cleanPhoneFromCell(data[i][5]), job:data[i][6]||"", image:data[i][7]||"", groupId:tid, groupName:data[i][9]||""});
    }
  }
  return createJsonResponse({members:members});
}
function handleAddGroup(data) {
  var sheet = getOrCreateGroupsSheet(); var gid = getNextGroupId(); var at = new Date().toISOString();
  sheet.appendRow([gid, data.name||"", data.totalMeals||0, at]);
  return createJsonResponse({status:"SUCCESS", group:{groupId:gid, name:data.name, totalMeals:data.totalMeals||0, createdAt:at}});
}
function handleUpdateGroup(data) {
  var sheet = getOrCreateGroupsSheet(); var sd = sheet.getDataRange().getValues(); var tid = parseInt(data.groupId);
  for (var i = 1; i < sd.length; i++) {
    if (parseInt(sd[i][0])===tid) {
      if (data.name!==undefined) sheet.getRange(i+1,2).setValue(data.name);
      if (data.totalMeals!==undefined) sheet.getRange(i+1,3).setValue(data.totalMeals);
      return createJsonResponse({status:"SUCCESS"});
    }
  }
  return createJsonResponse({status:"ERROR", error:"Group not found"});
}
function handleDeleteGroup(data) {
  var gs = getOrCreateGroupsSheet(); var ms = getSheet(SHEET_NAME); var tid = parseInt(data.groupId);
  var md = ms.getDataRange().getValues();
  for (var i = 1; i < md.length; i++) { if (parseInt(md[i][8])===tid) { ms.getRange(i+1,HEADERS.GROUP_ID).setValue(""); ms.getRange(i+1,HEADERS.GROUP_NAME).setValue(""); } }
  var gd = gs.getDataRange().getValues();
  for (var i = 1; i < gd.length; i++) { if (parseInt(gd[i][0])===tid) { gs.deleteRow(i+1); return createJsonResponse({status:"SUCCESS"}); } }
  return createJsonResponse({status:"ERROR", error:"Group not found"});
}
function handleSyncGroups(data) {
  var sheet = getOrCreateGroupsSheet(); var groups = data.groups||[]; var sd = sheet.getDataRange().getValues(); var ac=0,uc=0;
  for (var g of groups) {
    var gid = parseInt(g.groupId); var found = false;
    for (var i = 1; i < sd.length; i++) { if (parseInt(sd[i][0])===gid) { sheet.getRange(i+1,2).setValue(g.name||""); sheet.getRange(i+1,3).setValue(g.totalMeals||0); found=true; uc++; break; } }
    if (!found) { sheet.appendRow([gid, g.name||"", g.totalMeals||0, g.createdAt||new Date().toISOString()]); ac++; }
  }
  return createJsonResponse({status:"SUCCESS", addedCount:ac, updatedCount:uc});
}
function handleAddMemberToGroup(data) {
  var sheet = getSheet(SHEET_NAME); var sd = sheet.getDataRange().getValues();
  var uid = parseInt(data.userId); var gid = parseInt(data.groupId); var gn = data.groupName||"";
  for (var i = 1; i < sd.length; i++) {
    var cv = String(sd[i][0]); var nm = cv.match(/\d+/); var rnid = nm?parseInt(nm[0]):0;
    if (rnid===uid || cv===String(uid)) { sheet.getRange(i+1,HEADERS.GROUP_ID).setValue(gid); sheet.getRange(i+1,HEADERS.GROUP_NAME).setValue(gn); return createJsonResponse({status:"SUCCESS"}); }
  }
  return createJsonResponse({status:"ERROR", error:"User not found: "+uid});
}
function handleRemoveMemberFromGroup(data) {
  var sheet = getSheet(SHEET_NAME); var sd = sheet.getDataRange().getValues(); var uid = parseInt(data.userId);
  for (var i = 1; i < sd.length; i++) {
    var cv = String(sd[i][0]); var nm = cv.match(/\d+/); var rnid = nm?parseInt(nm[0]):0;
    if (rnid===uid || cv===String(uid)) { sheet.getRange(i+1,HEADERS.GROUP_ID).setValue(""); sheet.getRange(i+1,HEADERS.GROUP_NAME).setValue(""); return createJsonResponse({status:"SUCCESS"}); }
  }
  return createJsonResponse({status:"ERROR", error:"User not found: "+uid});
}
function handleSyncGroupMembers(data) {
  var sheet = getSheet(SHEET_NAME); var members = data.members||[]; var sd = sheet.getDataRange().getValues(); var cnt = 0;
  for (var m of members) { var uid = parseInt(m.id); for (var i = 1; i < sd.length; i++) { if (parseInt(sd[i][0])===uid) { sheet.getRange(i+1,HEADERS.GROUP_ID).setValue(m.groupId||""); sheet.getRange(i+1,HEADERS.GROUP_NAME).setValue(m.groupName||""); cnt++; break; } } }
  return createJsonResponse({status:"SUCCESS", updatedCount:cnt});
}
// ============================================================
// LEGACY ATTENDANCE HANDLERS
// ============================================================
function handleGetTodayAttendance(date) {
  var sheet = findTodayAttendanceSheet();
  if (!sheet) return createJsonResponse({records:[], error:null, success:true});
  var data = sheet.getDataRange().getValues(); var records = [];
  for (var i = 1; i < data.length; i++) {
    var r = data[i]; if (!r[0] && !r[1]) continue;
    var fc = String(r[0]||"").trim().toUpperCase();
    var nm = fc.match(/\d+/); var nid = nm?parseInt(nm[0]):0;
    records.push({fullCode:fc||null, id:nid, name:String(r[1]||""), count:parseInt(r[2])||1, loginTime:r[3]||null, consumptionTime:r[4]||null, loggedByStaffId:r[7]||null, loggedByStaffName:r[8]||null, loggedAtBranchId:r[9]||null, loggedAtBranchName:r[10]||null, consumedByStaffId:r[11]||null, consumedByStaffName:r[12]||null, consumedAtBranchId:r[13]||null, consumedAtBranchName:r[14]||null});
  }
  return createJsonResponse({records:records, error:null, success:true, totalRecords:records.length});
}
function handleGetTodayStats(date) { return createJsonResponse(getTodayStatsFromSheet()); }
function handleCheckUserConsumed(date, userId) {
  var s = checkUserStatusToday(parseInt(userId));
  return createJsonResponse({hasConsumed:s.hasConsumed, hasLoggedIn:s.hasLoggedIn, record:s.hasLoggedIn?{id:parseInt(userId), loginTime:s.loginTime, consumptionTime:s.consumptionTime}:null, error:s.error});
}
function getCrossBranchStats() {
  try {
    var sheet = findTodayAttendanceSheet();
    if (!sheet) return {date:getTodaySheetName(), homeBranchLogins:0, crossBranchLogins:0, homeBranchConsumptions:0, crossBranchConsumptions:0, error:null};
    var data = sheet.getDataRange().getValues();
    var hbl=0,cbl=0,hbc=0,cbc=0;
    for (var i = 1; i < data.length; i++) {
      var r = data[i]; if (!r[0]) continue;
      var lt = r[3]||""; var ct = r[4]||""; var ihb = r[16]; var ihc = r[17];
      if (lt!=="") { if (ihb==="TRUE"||ihb===true) hbl++; else if (ihb==="FALSE"||ihb===false) cbl++; }
      if (ct!=="") { if (ihc==="TRUE"||ihc===true) hbc++; else if (ihc==="FALSE"||ihc===false) cbc++; }
    }
    return {date:getTodaySheetName(), homeBranchLogins:hbl, crossBranchLogins:cbl, homeBranchConsumptions:hbc, crossBranchConsumptions:cbc, totalLogins:hbl+cbl, totalConsumptions:hbc+cbc, error:null};
  } catch(e) { return {error:e.toString()}; }
}
// ============================================================
// MIGRATION
// ============================================================
function getAttendanceSheets() {
  try {
    var ss = SpreadsheetApp.getActiveSpreadsheet(); var sheets = ss.getSheets(); var result = [];
    var dp = /^\d{2}[A-Za-z]{3}\d{4}$/;
    for (var s of sheets) { if (dp.test(s.getName())) result.push(s.getName()); }
    result.sort(function(a,b){return parseDateFromSheetName(b)-parseDateFromSheetName(a)});
    return {success:true, sheets:result, count:result.length};
  } catch(e) { return {success:false, sheets:[], error:e.toString()}; }
}
function parseDateFromSheetName(sn) {
  try { var m = {Jan:0,Feb:1,Mar:2,Apr:3,May:4,Jun:5,Jul:6,Aug:7,Sep:8,Oct:9,Nov:10,Dec:11}; return new Date(parseInt(sn.substring(5,9)),m[sn.substring(2,5)],parseInt(sn.substring(0,2))).getTime(); } catch(e) { return 0; }
}
function migrateAttendanceSheet(sheetName, oldPrefix, newPrefix) {
  try {
    var ss = SpreadsheetApp.getActiveSpreadsheet(); var sheet = ss.getSheetByName(sheetName);
    if (!sheet) return {success:false, sheetName:sheetName, updatedRows:0, error:"Sheet not found"};
    var lr = sheet.getLastRow(); if (lr<2) return {success:true, sheetName:sheetName, updatedRows:0};
    var range = sheet.getRange(2,1,lr-1,1); var values = range.getValues(); var cnt = 0;
    var lc = sheet.getLastColumn(); var hasCol6 = lc>=6;
    var cr = hasCol6?sheet.getRange(2,6,lr-1,1):null; var cv = hasCol6?cr.getValues():null;
    var nv = []; var ncv = []; var opu = oldPrefix.toUpperCase();
    for (var i = 0; i < values.length; i++) {
      var c = values[i][0]?values[i][0].toString().trim():"";
      if (c.toUpperCase().startsWith(opu)) { nv.push([newPrefix+c.substring(oldPrefix.length)]); cnt++; } else nv.push([c]);
      if (hasCol6 && cv) { var cc = cv[i][0]?cv[i][0].toString().trim():""; ncv.push([cc.toUpperCase().startsWith(opu)?newPrefix+cc.substring(oldPrefix.length):cc]); }
    }
    if (cnt>0) range.setValues(nv);
    if (hasCol6 && ncv.length>0) cr.setValues(ncv);
    return {success:true, sheetName:sheetName, updatedRows:cnt};
  } catch(e) { return {success:false, sheetName:sheetName, updatedRows:0, error:e.toString()}; }
}
function migrateAllAttendance(oldPrefix, newPrefix) {
  try {
    var sr = getAttendanceSheets(); if (!sr.success) return {success:false, sheetsProcessed:0, totalRowsUpdated:0, errors:[sr.error||"Failed"]};
    var total=0, cnt=0, errs=[], details=[];
    for (var s of sr.sheets) { var r = migrateAttendanceSheet(s,oldPrefix,newPrefix); details.push(r); if (r.success){cnt++;total+=r.updatedRows} else errs.push(s+": "+r.error); }
    return {success:errs.length===0, sheetsProcessed:cnt, totalRowsUpdated:total, errors:errs, details:details};
  } catch(e) { return {success:false, sheetsProcessed:0, totalRowsUpdated:0, errors:[e.toString()]}; }
}
// ============================================================
// Code.gs PART 3 -- paste right after Part 2
// ============================================================
// ============================================================
// SPRINT 16: STATISTICS API
// ============================================================
function getStatistics(e) {
  try {
    var date = e.parameter.date || getTodaySheetName();
    var branchId = e.parameter.branchId || null;
    var staffName = e.parameter.staffName || null;
    var mealCount = e.parameter.mealCount ? parseInt(e.parameter.mealCount) : null;
    var typeFilter = e.parameter.type || "all";
    var crossBranchFilter = e.parameter.crossBranch || "all";
    var fullCodeFilter = e.parameter.fullCode || null;
    var stats = calculateStatsForDate(date, branchId, staffName, mealCount, typeFilter, crossBranchFilter, fullCodeFilter);
    if (!fullCodeFilter) {
      var gs = getGuestStatsForDateInternal(date, branchId);
      stats.guestCount = gs.guestCount; stats.guestMeals = gs.guestMeals;
    } else { stats.guestCount=0; stats.guestMeals=0; }
    return {success:true, date:date, branchId:branchId, branchName:branchId?getBranchNameFromId(branchId):"All Branches", ...stats};
  } catch(err) { return {success:false, error:err.toString()}; }
}
function calculateStatsForDate(date, branchId, staffName, mealCountFilter, typeFilter, crossBranchFilter, fullCodeFilter) {
  var ss = SpreadsheetApp.getActiveSpreadsheet();
  var sheet = ss.getSheetByName(date);
  if (!sheet) return {loginCount:0,loginMeals:0,consumedCount:0,consumedMeals:0,remainingCount:0,remainingMeals:0,homeBranchLogins:0,crossBranchLogins:0,homeBranchConsumptions:0,crossBranchConsumptions:0,matchedRecords:[]};
  var data = sheet.getDataRange().getValues();
  var lc=0,lm=0,cc=0,cm=0,hbl=0,cbl=0,hbc=0,cbc=0;
  var matched = [];
  var bLow = branchId ? branchId.toLowerCase().trim() : null;
  var sLow = staffName ? staffName.toLowerCase().trim() : null;
  var fcUp = fullCodeFilter ? fullCodeFilter.toUpperCase().trim() : null;
  var hasType = data.length>0 && data[0].length>=19;

  for (var i = 1; i < data.length; i++) {
    var row = data[i];
    var rfc = String(row[0]||"").toUpperCase().trim(); if (!rfc) continue;
    // Skip guests
    var isG = false;
    if (hasType) { var tv = String(row[18]||"").toLowerCase().trim(); if (tv==="guest") isG=true; }
    if (!isG) { var ni = parseInt(rfc); if (!isNaN(ni) && ni<0) isG=true; }
    if (isG) continue;

    if (fcUp && rfc !== fcUp) continue;
    var rMeals = parseInt(row[2])||0;
    var lt = row[3]||""; var ct = row[4]||"";
    var lBranch = String(row[9]||"").toLowerCase().trim();
    var cBranch = String(row[13]||"").toLowerCase().trim();
    var lStaff = String(row[8]||"").toLowerCase().trim();
    var cStaff = String(row[12]||"").toLowerCase().trim();
    var ihb = row[16]; var ihc = row[17];

    if (mealCountFilter !== null) {
      if (mealCountFilter===4) { if (rMeals<4) continue; } else { if (rMeals!==mealCountFilter) continue; }
    }

    if (lt!=="") {
      var incL = true;
      if (bLow && lBranch!==bLow) incL=false;
      if (sLow && !lStaff.includes(sLow)) incL=false;
      if (crossBranchFilter==="home" && ihb!=="TRUE" && ihb!==true) incL=false;
      if (crossBranchFilter==="cross" && ihb!=="FALSE" && ihb!==false) incL=false;
      if (typeFilter==="consumed") incL=false;
      if (incL) { lc++; lm+=rMeals; if (ihb==="TRUE"||ihb===true) hbl++; else if (ihb==="FALSE"||ihb===false) cbl++; }
    }
    if (ct!=="") {
      var incC = true;
      if (bLow && cBranch!==bLow) incC=false;
      if (sLow && !cStaff.includes(sLow)) incC=false;
      if (crossBranchFilter==="home" && ihc!=="TRUE" && ihc!==true) incC=false;
      if (crossBranchFilter==="cross" && ihc!=="FALSE" && ihc!==false) incC=false;
      if (typeFilter==="login") incC=false;
      if (incC) { cc++; cm+=rMeals; if (ihc==="TRUE"||ihc===true) hbc++; else if (ihc==="FALSE"||ihc===false) cbc++; }
    }
    if (fcUp) {
      matched.push({fullCode:rfc, name:row[1]||"", mealCount:rMeals, loginTime:lt||null, consumptionTime:ct||null, loggedByStaffName:row[8]||"", loggedAtBranchId:row[9]||"", loggedAtBranchName:row[10]||"", consumedByStaffName:row[12]||"", consumedAtBranchId:row[13]||"", consumedAtBranchName:row[14]||"", isHomeBranch:ihb==="TRUE"||ihb===true, isHomeForConsumption:ihc==="TRUE"||ihc===true});
    }
  }
  var result = {loginCount:lc,loginMeals:lm,consumedCount:cc,consumedMeals:cm,remainingCount:lc-cc,remainingMeals:lm-cm,consumptionRate:lc>0?Math.round((cc/lc)*100):0,homeBranchLogins:hbl,crossBranchLogins:cbl,homeBranchConsumptions:hbc,crossBranchConsumptions:cbc};
  if (fcUp) result.matchedRecords = matched;
  return result;
}
function getStatisticsRange(e) {
  try {
    var df = e.parameter.dateFrom; var dt = e.parameter.dateTo; var bi = e.parameter.branchId||null;
    if (!df||!dt) return {success:false, error:"dateFrom and dateTo required"};
    var sheets = getSheetsBetweenDates(df,dt);
    var tl=0,tlm=0,tc=0,tcm=0,tg=0,tgm=0;
    for (var s of sheets) {
      var st = calculateStatsForDate(s,bi,null,null,"all","all",null);
      tl+=st.loginCount; tlm+=st.loginMeals; tc+=st.consumedCount; tcm+=st.consumedMeals;
      var gs = getGuestStatsForDateInternal(s,bi); tg+=gs.guestCount; tgm+=gs.guestMeals;
    }
    return {success:true, dateFrom:df, dateTo:dt, daysCount:sheets.length, branchId:bi, loginCount:tl, loginMeals:tlm, consumedCount:tc, consumedMeals:tcm, guestCount:tg, guestMeals:tgm};
  } catch(err) { return {success:false, error:err.toString()}; }
}
function getSheetsBetweenDates(dateFrom, dateTo) {
  var ss = SpreadsheetApp.getActiveSpreadsheet(); var result = [];
  var fd = parseSheetDateForStats(dateFrom); var td = parseSheetDateForStats(dateTo);
  if (!fd||!td) return [dateFrom];
  var dp = /^\d{2}[A-Za-z]{3}\d{4}$/;
  for (var s of ss.getSheets()) { var n = s.getName(); if (!dp.test(n)) continue; var d = parseSheetDateForStats(n); if (d && d>=fd && d<=td) result.push(n); }
  return result.sort();
}
function parseSheetDateForStats(sn) {
  try { var m={Jan:0,Feb:1,Mar:2,Apr:3,May:4,Jun:5,Jul:6,Aug:7,Sep:8,Oct:9,Nov:10,Dec:11}; return new Date(parseInt(sn.substring(5,9)),m[sn.substring(2,5)],parseInt(sn.substring(0,2))); } catch(e) { return null; }
}
function getBranchComparison(e) {
  try {
    var date = e.parameter.date || getTodaySheetName();
    var branches = getUniqueBranchesForStats(date);
    var bStats = [];
    for (var b of branches) {
      var s = calculateStatsForDate(date,b.branchId,null,null,"all","all",null);
      var gs = getGuestStatsForDateInternal(date,b.branchId);
      bStats.push({branchId:b.branchId, branchName:b.branchName, branchNameAr:b.branchNameAr||b.branchName, loginCount:s.loginCount, loginMeals:s.loginMeals, consumedCount:s.consumedCount, consumedMeals:s.consumedMeals, remainingCount:s.remainingCount, remainingMeals:s.remainingMeals, guestCount:gs.guestCount, guestMeals:gs.guestMeals, totalMeals:s.consumedMeals+gs.guestMeals, consumptionRate:s.consumptionRate, homeBranchLogins:s.homeBranchLogins, crossBranchLogins:s.crossBranchLogins, homeBranchConsumptions:s.homeBranchConsumptions, crossBranchConsumptions:s.crossBranchConsumptions});
    }
    var t = {branchId:"all", branchName:"Total", branchNameAr:"الإجمالي"};
    t.loginCount=bStats.reduce(function(s,b){return s+b.loginCount},0);
    t.loginMeals=bStats.reduce(function(s,b){return s+b.loginMeals},0);
    t.consumedCount=bStats.reduce(function(s,b){return s+b.consumedCount},0);
    t.consumedMeals=bStats.reduce(function(s,b){return s+b.consumedMeals},0);
    t.guestCount=bStats.reduce(function(s,b){return s+b.guestCount},0);
    t.guestMeals=bStats.reduce(function(s,b){return s+b.guestMeals},0);
    t.remainingCount=t.loginCount-t.consumedCount; t.remainingMeals=t.loginMeals-t.consumedMeals;
    t.totalMeals=t.consumedMeals+t.guestMeals; t.consumptionRate=t.loginCount>0?Math.round((t.consumedCount/t.loginCount)*100):0;
    return {success:true, date:date, branches:bStats, totals:t};
  } catch(err) { return {success:false, error:err.toString()}; }
}
function getUniqueBranchesForStats(date) {
  var ss = SpreadsheetApp.getActiveSpreadsheet(); var sheet = ss.getSheetByName(date);
  var def = [{branchId:"darmasr",branchName:"Dar Masr",branchNameAr:"دار مصر"},{branchId:"maadi",branchName:"Maadi",branchNameAr:"المعادي"},{branchId:"helwan",branchName:"Helwan",branchNameAr:"حلوان"}];
  if (!sheet) return def;
  var data = sheet.getDataRange().getValues(); var map = new Map();
  for (var i = 1; i < data.length; i++) {
    var lb = String(data[i][9]||"").toLowerCase().trim(); var ln = String(data[i][10]||"").trim();
    if (lb && !map.has(lb)) map.set(lb,{branchId:lb,branchName:ln||lb,branchNameAr:ln||lb});
    var cb = String(data[i][13]||"").toLowerCase().trim(); var cn = String(data[i][14]||"").trim();
    if (cb && !map.has(cb)) map.set(cb,{branchId:cb,branchName:cn||cb,branchNameAr:cn||cb});
  }
  return map.size>0 ? Array.from(map.values()) : def;
}
function getStaffPerformance(e) {
  try {
    var date = e.parameter.date || getTodaySheetName();
    var bi = e.parameter.branchId || null;
    var stats = calculateStaffStatsForDate(date,bi);
    stats.sort(function(a,b){return b.totalActions-a.totalActions});
    return {success:true, date:date, branchId:bi, staff:stats};
  } catch(err) { return {success:false, error:err.toString()}; }
}
function calculateStaffStatsForDate(date, branchId) {
  var ss = SpreadsheetApp.getActiveSpreadsheet(); var sheet = ss.getSheetByName(date);
  if (!sheet) return [];
  var data = sheet.getDataRange().getValues(); var map = new Map();
  var bLow = branchId ? branchId.toLowerCase().trim() : null;
  var hasType = data.length>0 && data[0].length>=19;

  for (var i = 1; i < data.length; i++) {
    var r = data[i]; if (!r[0]) continue;
    // Skip guests for login/consume counts
    var isG = false;
    if (hasType) { if (String(r[18]||"").toLowerCase().trim()==="guest") isG=true; }
    if (!isG) { var ni = parseInt(r[0]); if (!isNaN(ni) && ni<0) isG=true; }

    if (!isG) {
      var lt = r[3]||""; var ct = r[4]||"";
      if (lt!=="") {
        var sn = String(r[8]||"").trim(); var sb = String(r[9]||"").toLowerCase().trim();
        if ((!bLow||sb===bLow) && sn) {
          var k = sn.toLowerCase();
          if (!map.has(k)) map.set(k,{staffId:String(r[7]||"").trim(),staffName:sn,branchId:sb,branchName:String(r[10]||"").trim(),loginCount:0,consumeCount:0,guestCount:0});
          map.get(k).loginCount++;
        }
      }
      if (ct!=="") {
        var sn2 = String(r[12]||"").trim(); var sb2 = String(r[13]||"").toLowerCase().trim();
        if ((!bLow||sb2===bLow) && sn2) {
          var k2 = sn2.toLowerCase();
          if (!map.has(k2)) map.set(k2,{staffId:String(r[11]||"").trim(),staffName:sn2,branchId:sb2,branchName:String(r[14]||"").trim(),loginCount:0,consumeCount:0,guestCount:0});
          map.get(k2).consumeCount++;
        }
      }
    } else {
      // Guest row - count for guest-serving staff
      var gsn = String(r[12]||r[8]||"").trim();
      var gsb = String(r[13]||r[9]||"").toLowerCase().trim();
      if ((!bLow||gsb===bLow) && gsn) {
        var gk = gsn.toLowerCase();
        if (!map.has(gk)) map.set(gk,{staffId:"",staffName:gsn,branchId:gsb,branchName:"",loginCount:0,consumeCount:0,guestCount:0});
        map.get(gk).guestCount++;
      }
    }
  }

  // Legacy Guests sheet
  var gc = getGuestCountsByStaffInternal(date,branchId);
  for (var sk in gc) {
    var k = sk.toLowerCase();
    if (map.has(k)) map.get(k).guestCount+=gc[sk];
    else map.set(k,{staffId:"",staffName:sk,branchId:branchId||"",branchName:"",loginCount:0,consumeCount:0,guestCount:gc[sk]});
  }
  return Array.from(map.values()).map(function(s){return {...s, totalActions:s.loginCount+s.consumeCount+s.guestCount}});
}
function getGuestStatsForDateAPI(e) {
  try {
    var date = e.parameter.date||getTodaySheetName(); var bi = e.parameter.branchId||null;
    var s = getGuestStatsForDateInternal(date,bi);
    return {success:true, date:date, branchId:bi, ...s};
  } catch(err) { return {success:false, error:err.toString()}; }
}
function getGuestStatsForDateInternal(date, branchId) {
  var gc=0, gm=0; var bLow = branchId?branchId.toLowerCase().trim():null;
  var ss = SpreadsheetApp.getActiveSpreadsheet();
  // 1. Daily sheet Type="guest"
  var ds = ss.getSheetByName(date);
  if (ds) {
    var dd = ds.getDataRange().getValues();
    var ht = dd.length>0 && dd[0].length>=19;
    for (var i = 1; i < dd.length; i++) {
      var r = dd[i]; if (!r[0] && r[0]!==0) continue;
      var isG = false;
      if (ht) { if (String(r[18]||"").toLowerCase().trim()==="guest") isG=true; }
      if (!isG) { var ni = parseInt(r[0]); if (!isNaN(ni) && ni<0) isG=true; }
      if (!isG) continue;
      if (bLow) { var rb = String(r[13]||r[9]||"").toLowerCase().trim(); if (rb!==bLow) continue; }
      gc++; gm+=parseInt(r[2])||1;
    }
  }
  // 2. Legacy Guests sheet
  var gs = ss.getSheetByName("Guests");
  if (gs) {
    var gd = gs.getDataRange().getValues(); var h = gd[0];
    var dc = findHeaderIndexForStats(h,["date","servedAt","servedDate","createdAt","todayDate"]);
    var mc = findHeaderIndexForStats(h,["mealCount","meals","count"]);
    var bc = findHeaderIndexForStats(h,["branchId","branch"]);
    if (dc!==-1) {
      for (var i = 1; i < gd.length; i++) {
        var rd = gd[i][dc]; var dm = false;
        if (rd) { var s = String(rd).trim(); if (s===date||s.includes(date)) dm=true; else if (rd instanceof Date && formatDateAsSheetNameForStats(rd)===date) dm=true; }
        if (!dm) continue;
        if (bLow && bc!==-1 && String(gd[i][bc]||"").toLowerCase().trim()!==bLow) continue;
        gc++; gm+=mc!==-1?(parseInt(gd[i][mc])||1):1;
      }
    }
  }
  return {guestCount:gc, guestMeals:gm};
}
function getGuestCountsByStaffInternal(date, branchId) {
  var ss = SpreadsheetApp.getActiveSpreadsheet(); var sheet = ss.getSheetByName("Guests");
  if (!sheet) return {};
  var data = sheet.getDataRange().getValues(); var h = data[0];
  var dc = findHeaderIndexForStats(h,["date","servedAt","servedDate","createdAt","todayDate"]);
  var sc = findHeaderIndexForStats(h,["staffName","staff","servedBy"]);
  var bc = findHeaderIndexForStats(h,["branchId","branch"]);
  if (dc===-1||sc===-1) return {};
  var counts = {}; var bLow = branchId?branchId.toLowerCase().trim():null;
  for (var i = 1; i < data.length; i++) {
    var rd = data[i][dc]; var dm = false;
    if (rd) { var s = String(rd).trim(); if (s===date||s.includes(date)) dm=true; else if (rd instanceof Date && formatDateAsSheetNameForStats(rd)===date) dm=true; }
    if (!dm) continue;
    if (bLow && bc!==-1 && String(data[i][bc]||"").toLowerCase().trim()!==bLow) continue;
    var sn = String(data[i][sc]||"").trim();
    if (sn) counts[sn] = (counts[sn]||0)+1;
  }
  return counts;
}
function findHeaderIndexForStats(headers, names) {
  for (var i = 0; i < headers.length; i++) {
    var h = String(headers[i]).toLowerCase().trim();
    for (var n of names) { if (h===n.toLowerCase()||h.includes(n.toLowerCase())) return i; }
  }
  return -1;
}
function formatDateAsSheetNameForStats(date) {
  var m = ["Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sep","Oct","Nov","Dec"];
  return String(date.getDate()).padStart(2,'0') + m[date.getMonth()] + date.getFullYear();
}
function getBranchNameFromId(branchId) {
  var n = {"darmasr":"دار مصر","maadi":"المعادي","helwan":"حلوان"};
  return n[branchId.toLowerCase()] || branchId;
}
// ============================================================
// ============================================================
// SPRINT G1: GUEST SYSTEM
// ============================================================
// ============================================================
function getOrCreateGuestPhonesSheet() {
  var ss = SpreadsheetApp.getActiveSpreadsheet();
  var sheet = ss.getSheetByName(GUEST_PHONE_SHEET_NAME);
  if (!sheet) {
    sheet = ss.insertSheet(GUEST_PHONE_SHEET_NAME);
    var headers = ["Phone","Name","TotalVisits","TotalMeals","LastDate","LastBranch","LastBranchId","LastStaff","LastStaffId","Promoted"];
    sheet.getRange(1,1,1,headers.length).setValues([headers]);
    sheet.getRange(1,1,1,headers.length).setFontWeight("bold");
    sheet.setFrozenRows(1);
    sheet.getRange(2,1,sheet.getMaxRows()-1,1).setNumberFormat('@');
  }
  return sheet;
}
function generateNegativeGuestId(sheet) {
  var data = sheet.getDataRange().getValues(); var minId = 0;
  for (var i = 1; i < data.length; i++) {
    var id = data[i][0]; if (id!==null && id!=="") { var n = parseInt(id); if (!isNaN(n) && n<minId) minId=n; }
  }
  return minId===0 ? -1 : minId-1;
}
// ============================================================
// ADD GUEST
// ============================================================
function addGuest(params) {
  try {
    var name = params.name || null;
    var mealCount = parseInt(params.mealCount) || 1;
    var phone = params.phone || null;
    var staffId = params.staffId || "";
    var staffName = params.staffName || "";
    var branchId = params.branchId || "";
    var branchName = params.branchName || "";
    var servedTime = params.servedTime || getCurrentTime();

    var sheet = getOrCreateTodayAttendanceSheet();
    ensureTypeColumn(sheet);
    var guestId = generateNegativeGuestId(sheet);
    var guestName = name ? "[ضيف] " + name : "[ضيف] ضيف#" + Math.abs(guestId);

    var newRow = new Array(19).fill("");
    newRow[0] = guestId;
    newRow[1] = guestName;
    newRow[2] = mealCount;
    newRow[3] = "";              // no login for guests
    newRow[4] = servedTime;      // instant serve
    newRow[5] = "";
    newRow[6] = "";
    newRow[7] = staffId;
    newRow[8] = staffName;
    newRow[9] = branchId;
    newRow[10] = branchName;
    newRow[11] = staffId;
    newRow[12] = staffName;
    newRow[13] = branchId;
    newRow[14] = branchName;
    newRow[15] = "";
    newRow[16] = "";
    newRow[17] = "";
    newRow[18] = "guest";

    sheet.appendRow(newRow);
    Logger.log("Guest added: #" + guestId + " " + guestName);

    // Upsert GuestPhones (if phone provided)
    if (phone && phone.trim() !== "") {
      upsertGuestPhone(phone.trim(), name||"", mealCount, branchId, branchName, staffId, staffName);
    }

    return {success:true, guestId:guestId, name:guestName, mealCount:mealCount, type:"guest", phone:phone||null, servedTime:servedTime};
  } catch(e) {
    Logger.log("Error addGuest: " + e.toString());
    return {success:false, error:e.toString()};
  }
}
// ============================================================
// UPSERT GUEST PHONE
// ============================================================
function upsertGuestPhone(phone, name, mealCount, branchId, branchName, staffId, staffName) {
  try {
    var sheet = getOrCreateGuestPhonesSheet();
    var data = sheet.getDataRange().getValues();
    var phoneStr = String(phone).trim();
    var todayDate = getTodaySheetName();

    for (var i = 1; i < data.length; i++) {
      var rowPhone = String(data[i][GUEST_PHONE_HEADERS.PHONE-1]).trim();
      if (rowPhone === phoneStr) {
        var rn = i + 1;
        var cv = parseInt(data[i][GUEST_PHONE_HEADERS.TOTAL_VISITS-1]) || 0;
        var cm = parseInt(data[i][GUEST_PHONE_HEADERS.TOTAL_MEALS-1]) || 0;
        if (name && name.trim()!=="") sheet.getRange(rn, GUEST_PHONE_HEADERS.NAME).setValue(name);
        sheet.getRange(rn, GUEST_PHONE_HEADERS.TOTAL_VISITS).setValue(cv+1);
        sheet.getRange(rn, GUEST_PHONE_HEADERS.TOTAL_MEALS).setValue(cm+mealCount);
        sheet.getRange(rn, GUEST_PHONE_HEADERS.LAST_DATE).setValue(todayDate);
        sheet.getRange(rn, GUEST_PHONE_HEADERS.LAST_BRANCH).setValue(branchName||"");
        sheet.getRange(rn, GUEST_PHONE_HEADERS.LAST_BRANCH_ID).setValue(branchId||"");
        sheet.getRange(rn, GUEST_PHONE_HEADERS.LAST_STAFF).setValue(staffName||"");
        sheet.getRange(rn, GUEST_PHONE_HEADERS.LAST_STAFF_ID).setValue(staffId||"");
        Logger.log("Updated GuestPhone: " + phoneStr + " visits:" + (cv+1));
        return;
      }
    }
    // New record
    sheet.appendRow([phoneStr, name||"", 1, mealCount, todayDate, branchName||"", branchId||"", staffName||"", staffId||"", ""]);
    setPhoneValue(sheet, sheet.getLastRow(), GUEST_PHONE_HEADERS.PHONE, phoneStr);
    Logger.log("New GuestPhone: " + phoneStr);
  } catch(e) {
    Logger.log("Error upsertGuestPhone: " + e.toString());
  }
}
// ============================================================
// CHECK GUEST PHONE
// ============================================================
function checkGuestPhone(phone) {
  try {
    if (!phone || phone.trim()==="") return {success:false, found:false, error:"Empty phone"};
    var phoneStr = String(phone).trim();
    var sheet = getOrCreateGuestPhonesSheet();
    var data = sheet.getDataRange().getValues();
    for (var i = 1; i < data.length; i++) {
      var rp = String(data[i][GUEST_PHONE_HEADERS.PHONE-1]).trim();
      if (rp === phoneStr) {
        return {
          success:true, found:true, phone:rp,
          name:data[i][GUEST_PHONE_HEADERS.NAME-1]||"",
          totalVisits:parseInt(data[i][GUEST_PHONE_HEADERS.TOTAL_VISITS-1])||0,
          totalMeals:parseInt(data[i][GUEST_PHONE_HEADERS.TOTAL_MEALS-1])||0,
          lastDate:data[i][GUEST_PHONE_HEADERS.LAST_DATE-1]||"",
          lastBranch:data[i][GUEST_PHONE_HEADERS.LAST_BRANCH-1]||"",
          lastBranchId:data[i][GUEST_PHONE_HEADERS.LAST_BRANCH_ID-1]||"",
          lastStaff:data[i][GUEST_PHONE_HEADERS.LAST_STAFF-1]||"",
          lastStaffId:data[i][GUEST_PHONE_HEADERS.LAST_STAFF_ID-1]||"",
          promoted:data[i][GUEST_PHONE_HEADERS.PROMOTED-1]||null
        };
      }
    }
    return {success:true, found:false, phone:phoneStr};
  } catch(e) { return {success:false, found:false, error:e.toString()}; }
}
// ============================================================
// GET GUEST PHONES
// ============================================================
function getGuestPhones(branchId) {
  try {
    var sheet = getOrCreateGuestPhonesSheet();
    var data = sheet.getDataRange().getValues();
    var guests = []; var bLow = branchId ? branchId.toLowerCase().trim() : null;
    for (var i = 1; i < data.length; i++) {
      var r = data[i]; var p = String(r[GUEST_PHONE_HEADERS.PHONE-1]).trim();
      if (!p) continue;
      if (bLow) { var rb = String(r[GUEST_PHONE_HEADERS.LAST_BRANCH_ID-1]||"").toLowerCase().trim(); if (rb!==bLow) continue; }
      guests.push({
        phone:p, name:r[1]||"", totalVisits:parseInt(r[2])||0, totalMeals:parseInt(r[3])||0,
        lastDate:r[4]||"", lastBranch:r[5]||"", lastBranchId:r[6]||"",
        lastStaff:r[7]||"", lastStaffId:r[8]||"", promoted:r[9]||null
      });
    }
    return {success:true, guests:guests, count:guests.length};
  } catch(e) { return {success:false, guests:[], count:0, error:e.toString()}; }
}
// ============================================================
// PROMOTE GUEST -> BENEFICIARY
// ============================================================
function promoteGuest(params) {
  try {
    var phone = params.phone;
    var name = params.name || null;
    var mealCount = parseInt(params.mealCount) || 1;
    var fullCode = params.fullCode || null;  // from Android
    var branchPrefix = params.branchPrefix;
    var branchId = params.branchId || "";
    var branchName = params.branchName || "";
    var staffId = params.staffId || "";
    var staffName = params.staffName || "";

    if (!phone || phone.trim()==="") return {success:false, error:"Phone required"};
    if (!branchPrefix && !fullCode) return {success:false, error:"Branch prefix or fullCode required"};

    var phoneStr = String(phone).trim();

    // Find in GuestPhones
    var gSheet = getOrCreateGuestPhonesSheet();
    var gData = gSheet.getDataRange().getValues();
    var gRow = -1; var guestName = name;
    for (var i = 1; i < gData.length; i++) {
      if (String(gData[i][0]).trim() === phoneStr) {
        gRow = i;
        if (!guestName || guestName.trim()==="") guestName = gData[i][1]||"";
        var promoted = gData[i][GUEST_PHONE_HEADERS.PROMOTED-1];
        if (promoted && String(promoted).trim()!=="") {
          return {success:false, error:"Already promoted as: "+promoted, fullCode:String(promoted).trim()};
        }
        break;
      }
    }

    if (!guestName || guestName.trim()==="") guestName = "ضيف " + phoneStr;
    var beneficiaryName = guestName.replace("[ضيف] ","").replace("[ضيف]","").trim();
    if (!beneficiaryName) beneficiaryName = guestName;

    // FIX: Use fullCode from Android if provided, fallback to server generation
    if (!fullCode || fullCode.trim() === "") {
      // Fallback: generate on server (backward compatibility)
      var nextId = getNextId();
      fullCode = branchPrefix.toUpperCase() + nextId;
      Logger.log("No fullCode from Android, generated fallback: " + fullCode);
    } else {
      fullCode = String(fullCode).toUpperCase().trim();
      Logger.log("Using fullCode from Android: " + fullCode);
    }

    // Check if code already exists in MembersList
    var mSheet = getSheet(SHEET_NAME);
    var mData = mSheet.getDataRange().getValues();
    for (var j = 1; j < mData.length; j++) {
      if (String(mData[j][0]).toUpperCase().trim() === fullCode) {
        return {success:false, error:"Code already exists: " + fullCode};
      }
    }

    // Add to MembersList
    var nr = new Array(18).fill("");
    nr[HEADERS.ID-1] = fullCode;
    nr[HEADERS.NAME-1] = beneficiaryName;
    nr[HEADERS.COUNT-1] = mealCount;
    nr[HEADERS.ADDED_BY-1] = staffId;
    nr[HEADERS.ADDED_BY_NAME-1] = staffName;
    nr[HEADERS.ADDED_AT-1] = new Date().toISOString();
    nr[HEADERS.BRANCH_ID-1] = branchId;
    nr[HEADERS.BRANCH_NAME-1] = branchName;
    mSheet.appendRow(nr);
    setPhoneValue(mSheet, mSheet.getLastRow(), HEADERS.PHONE_NUMBER, phoneStr);
    Logger.log("Promoted: " + fullCode + " (" + beneficiaryName + ")");

    // Mark promoted in GuestPhones
    if (gRow >= 0) {
      gSheet.getRange(gRow+1, GUEST_PHONE_HEADERS.PROMOTED).setValue(fullCode);
    }

    return {success:true, fullCode:fullCode, name:beneficiaryName, phone:phoneStr, mealCount:mealCount};
  } catch(e) {
    Logger.log("Error promoteGuest: " + e.toString());
    return {success:false, error:e.toString()};
  }
}
// ============================================================
// GET TODAY GUESTS (from daily sheet Type="guest")
// ============================================================
function getTodayGuests(branchId, date) {
  try {
    var sheetName = date || getTodaySheetName();
    var ss = SpreadsheetApp.getActiveSpreadsheet();
    var sheet = ss.getSheetByName(sheetName);
    if (!sheet) return {success:true, date:sheetName, guests:[], count:0, totalMeals:0};

    var data = sheet.getDataRange().getValues();
    var guests = []; var totalMeals = 0;
    var bLow = branchId ? branchId.toLowerCase().trim() : null;
    var hasType = data.length>0 && data[0].length>=19;

    for (var i = 1; i < data.length; i++) {
      var r = data[i]; if (!r[0] && r[0]!==0) continue;
      var isG = false;
      if (hasType) { if (String(r[18]||"").toLowerCase().trim()==="guest") isG=true; }
      if (!isG) { var ni = parseInt(r[0]); if (!isNaN(ni) && ni<0) isG=true; }
      if (!isG) continue;

      if (bLow) { var rb = String(r[13]||r[9]||"").toLowerCase().trim(); if (rb!==bLow) continue; }
      var mc = parseInt(r[2])||1; totalMeals += mc;
      guests.push({guestId:parseInt(r[0]),name:r[1]||"",mealCount:mc,servedTime:r[4]||"",staffId:r[12]||r[7]||"",staffName:r[12]||r[8]||"",branchId:r[13]||r[9]||"",branchName:r[14]||r[10]||""});
    }
    return {success:true, date:sheetName, guests:guests, count:guests.length, totalMeals:totalMeals};
  } catch(e) { return {success:false, guests:[], count:0, totalMeals:0, error:e.toString()}; }
}
// ============================================================
// TEST FUNCTIONS
// ============================================================
function testAddGuest() {
  return addGuest({name:"Test Guest",mealCount:"2",phone:"01099999999",staffId:"s1",staffName:"Test Staff",branchId:"darmasr",branchName:"دار مصر",servedTime:new Date().toISOString()});
}
function testCheckGuestPhone() { return checkGuestPhone("01099999999"); }
function testGetGuestPhones() { return getGuestPhones(null); }
function testGetTodayGuests() { return getTodayGuests(null,null); }
function testPromoteGuest() {
  return promoteGuest({phone:"01099999999",branchPrefix:"DMQ",branchId:"darmasr",branchName:"دار مصر",staffId:"s1",staffName:"Test Staff"});
}
