/**
 * Shared configuration and Firebase Admin references
 */
import * as admin from "firebase-admin";

export const db = admin.firestore();
export const rtdb = admin.database();
export const auth = admin.auth();
export const storage = admin.storage();

// Collection paths
export const COLLECTIONS = {
  ORGANIZATIONS: "organizations",
  USER_ORGS: "user_orgs",
  ORGS: "orgs", // org-scoped data root
} as const;

// Subscription tiers and their limits
export const TIER_LIMITS = {
  basic: {
    maxBranches: 1,
    maxBeneficiaries: 200,
    maxStaff: 3,
  },
  pro: {
    maxBranches: 3,
    maxBeneficiaries: 1000,
    maxStaff: 10,
  },
  enterprise: {
    maxBranches: -1, // unlimited
    maxBeneficiaries: -1,
    maxStaff: -1,
  },
} as const;

export type SubscriptionTier = keyof typeof TIER_LIMITS;
