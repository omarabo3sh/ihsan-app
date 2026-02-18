/**
 * Authentication middleware for Cloud Functions
 * Verifies Firebase Auth token and extracts user info
 */
import * as functions from "firebase-functions";
import { auth } from "../config";

export interface AuthContext {
  uid: string;
  email: string | undefined;
}

/**
 * Verify that the request has a valid Firebase Auth token
 * For use with HTTPS Callable functions, context.auth is automatic
 */
export function verifyAuth(
  context: functions.https.CallableContext
): AuthContext {
  if (!context.auth) {
    throw new functions.https.HttpsError(
      "unauthenticated",
      "Authentication required"
    );
  }

  return {
    uid: context.auth.uid,
    email: context.auth.token.email,
  };
}

/**
 * Verify that the user belongs to the specified organization
 */
export async function verifyOrgAccess(
  uid: string,
  orgId: string
): Promise<string> {
  const { db, COLLECTIONS } = await import("../config");

  const userOrgDoc = await db
    .collection(COLLECTIONS.USER_ORGS)
    .doc(uid)
    .get();

  if (!userOrgDoc.exists) {
    throw new functions.https.HttpsError(
      "permission-denied",
      "User does not belong to any organization"
    );
  }

  const data = userOrgDoc.data();
  if (data?.orgId !== orgId) {
    throw new functions.https.HttpsError(
      "permission-denied",
      "User does not belong to this organization"
    );
  }

  return data.role || "staff";
}
