/**
 * org-create: Create a new organization
 *
 * Called when a new user signs up and creates their organization.
 * Sets up the org document, links the user as owner, and creates
 * the initial branch.
 */
import * as functions from "firebase-functions";
import { db, COLLECTIONS } from "../config";
import { verifyAuth } from "../middleware/auth";

interface CreateOrgRequest {
  orgName: string;
  firstBranchName: string;
}

export const orgCreate = functions.https.onCall(
  async (data: CreateOrgRequest, context) => {
    // 1. Verify authentication
    const authContext = verifyAuth(context);

    // 2. Validate input
    if (!data.orgName || data.orgName.trim().length < 2) {
      throw new functions.https.HttpsError(
        "invalid-argument",
        "Organization name must be at least 2 characters"
      );
    }

    if (!data.firstBranchName || data.firstBranchName.trim().length < 2) {
      throw new functions.https.HttpsError(
        "invalid-argument",
        "Branch name must be at least 2 characters"
      );
    }

    // 3. Check if user already has an org
    const existingOrg = await db
      .collection(COLLECTIONS.USER_ORGS)
      .doc(authContext.uid)
      .get();

    if (existingOrg.exists) {
      throw new functions.https.HttpsError(
        "already-exists",
        "User already belongs to an organization"
      );
    }

    // 4. Create organization
    const orgRef = db.collection(COLLECTIONS.ORGANIZATIONS).doc();
    const orgId = orgRef.id;
    const now = new Date().toISOString();

    const orgData = {
      name: data.orgName.trim(),
      ownerUid: authContext.uid,
      createdAt: now,
      tier: "basic",
      status: "active",
      limits: {
        maxBranches: 1,
        maxBeneficiaries: 200,
        maxStaff: 3,
      },
      trialEndsAt: new Date(
        Date.now() + 14 * 24 * 60 * 60 * 1000
      ).toISOString(), // 14-day trial
    };

    // 5. Create first branch
    const branchId = `BR-${Date.now()}`;
    const branchData = {
      id: branchId,
      name: data.firstBranchName.trim(),
      orgId: orgId,
      createdAt: now,
      prefix: "A", // Default prefix
      isActive: true,
    };

    // 6. Link user to org
    const userOrgData = {
      orgId: orgId,
      role: "owner",
      joinedAt: now,
    };

    // 7. Batch write
    const batch = db.batch();
    batch.set(orgRef, orgData);
    batch.set(
      db
        .collection(COLLECTIONS.ORGS)
        .doc(orgId)
        .collection("branches")
        .doc(branchId),
      branchData
    );
    batch.set(
      db.collection(COLLECTIONS.USER_ORGS).doc(authContext.uid),
      userOrgData
    );

    await batch.commit();

    functions.logger.info(
      `Organization created: ${orgId} (${data.orgName}) by ${authContext.uid}`
    );

    return {
      success: true,
      orgId: orgId,
      branchId: branchId,
      message: "Organization created successfully",
    };
  }
);
