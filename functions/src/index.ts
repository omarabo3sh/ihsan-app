/**
 * Ihsan (إحسان) - Firebase Cloud Functions
 *
 * Central business logic layer for both Android and iOS apps.
 * All critical operations go through these functions to ensure
 * consistent validation and enforcement across platforms.
 */

import * as admin from "firebase-admin";

admin.initializeApp();

// === Organization Management ===
export { orgCreate } from "./org/createOrg";
// export { orgGet } from "./org/getOrg";
// export { orgUpdate } from "./org/updateOrg";

// === Attendance (replaces Google Apps Script) ===
// export { attendanceLogin } from "./attendance/loginUser";
// export { attendanceConsume } from "./attendance/consumeUser";
// export { attendanceGetQueue } from "./attendance/getQueue";

// === Beneficiary Management ===
// export { beneficiaryAdd } from "./beneficiary/addBeneficiary";
// export { beneficiaryList } from "./beneficiary/listBeneficiaries";
// export { beneficiarySearch } from "./beneficiary/searchBeneficiary";

// === Staff & Branch ===
// export { staffAdd } from "./staff/addStaff";
// export { branchAdd } from "./branch/addBranch";

// === Subscription ===
// export { verifyGooglePurchase } from "./subscription/verifyGoogle";
// export { verifyApplePurchase } from "./subscription/verifyApple";

// === Admin ===
// export { adminListOrgs } from "./admin/listOrgs";
// export { adminSuspendOrg } from "./admin/suspendOrg";
