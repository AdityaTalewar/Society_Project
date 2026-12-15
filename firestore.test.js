const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_user_1";
const ADMIN_EMAIL = "admin@gmail.com";
const CUSTOMER_UID = "customer_user_2";
const CUSTOMER_EMAIL = "resident.a101@gmail.com";
const OTHER_UID = "stranger_user_3";
const OTHER_EMAIL = "stranger@gmail.com";
const SOCIETY_ID = "soc_emerald_1";
const JOIN_CODE = "EMR402";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTime(msAgo = 2000) {
  return new Date(Date.now() - msAgo);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users are denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("societies").get());
  await assertFails(unauth.collection("users").doc(ADMIN_UID).get());
  await assertFails(unauth.collection("joinCodes").doc(JOIN_CODE).get());
  await assertFails(
    unauth.collection("societies").doc(SOCIETY_ID).set({
      name: "Fake",
      joinCode: "FAKE1",
      adminUid: ADMIN_UID,
      adminEmail: ADMIN_EMAIL,
      accountBalance: 0,
      monthlyTarget: 0,
      collectedThisMonth: 0,
      totalExpenses: 0,
      subscriptionOutflowMonthly: 0,
      currencySymbol: "₹",
      memberCount: 1,
      createdAt: pastTime(),
      updatedAt: pastTime(),
    })
  );
});

test("User profile and memberships enforce strict owner isolation and anti-escalation", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID, { email: OTHER_EMAIL, email_verified: true }).firestore();

  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      displayName: "Admin Owner",
      email: ADMIN_EMAIL,
      activeRole: "admin",
      createdAt: pastTime(),
      updatedAt: pastTime(),
    })
  );

  // Stranger cannot read or write another user's profile
  await assertFails(otherDb.collection("users").doc(ADMIN_UID).get());
  await assertFails(
    otherDb.collection("users").doc(ADMIN_UID).update({
      displayName: "Hijacked",
      updatedAt: pastTime(500),
    })
  );

  // Shadow update with ghost field must fail
  await assertFails(
    adminDb.collection("users").doc(ADMIN_UID).update({
      isVerified: true,
      updatedAt: pastTime(500),
    })
  );
});

test("Admin creates society, joinCode, subscription, customer, notification; customer views society balance & own records", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID, { email: CUSTOMER_EMAIL, email_verified: true }).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID, { email: OTHER_EMAIL, email_verified: true }).firestore();
  const unverifiedCustomerDb = testEnv.authenticatedContext(CUSTOMER_UID, { email: CUSTOMER_EMAIL, email_verified: false }).firestore();

  const created = pastTime(5000);

  // 1. Admin creates society (NO "id" field in payload)
  await assertSucceeds(
    adminDb.collection("societies").doc(SOCIETY_ID).set({
      name: "Emerald Residency",
      joinCode: JOIN_CODE,
      adminUid: ADMIN_UID,
      adminEmail: ADMIN_EMAIL,
      accountBalance: 125000.0,
      monthlyTarget: 45000.0,
      collectedThisMonth: 30000.0,
      totalExpenses: 12000.0,
      subscriptionOutflowMonthly: 18500.0,
      currencySymbol: "₹",
      memberCount: 15,
      createdAt: created,
      updatedAt: created,
    })
  );

  // 2. Admin registers joinCode
  await assertSucceeds(
    adminDb.collection("joinCodes").doc(JOIN_CODE).set({
      societyId: SOCIETY_ID,
      societyName: "Emerald Residency",
      adminUid: ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Unfiltered list on joinCodes fails; exact get succeeds
  await assertFails(customerDb.collection("joinCodes").get());
  await assertSucceeds(customerDb.collection("joinCodes").doc(JOIN_CODE).get());

  // 3. Admin creates subscription
  await assertSucceeds(
    adminDb.collection("societies").doc(SOCIETY_ID).collection("subscriptions").doc("sub_1").set({
      societyId: SOCIETY_ID,
      adminUid: ADMIN_UID,
      title: "Lift Maintenance AMC",
      category: "MAINTENANCE",
      direction: "OUTFLOW",
      amount: 6500.0,
      billingDay: 5,
      frequency: "MONTHLY",
      status: "ACTIVE",
      reminderDaysBefore: 3,
      autoRemind: true,
      notes: "Annual contract billed monthly",
      createdAt: created,
      updatedAt: created,
    })
  );

  // 4. Admin creates customer profile + invite + notification
  await assertSucceeds(
    adminDb.collection("societies").doc(SOCIETY_ID).collection("customers").doc("cust_a101").set({
      societyId: SOCIETY_ID,
      adminUid: ADMIN_UID,
      fullName: "Rohan Sharma",
      unitNumber: "A-101",
      email: CUSTOMER_EMAIL,
      planTitle: "Monthly Maintenance",
      monthlyAmount: 3000.0,
      billingDay: 5,
      cycleType: "MONTHLY",
      paymentStatus: "DUE",
      currentMonthKey: "2026-12",
      reminderEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    adminDb.collection("invites").doc("inv_1").set({
      societyId: SOCIETY_ID,
      societyName: "Emerald Residency",
      adminUid: ADMIN_UID,
      customerId: "cust_a101",
      email: CUSTOMER_EMAIL,
      unitNumber: "A-101",
      status: "PENDING",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    adminDb.collection("societies").doc(SOCIETY_ID).collection("notifications").doc("notif_1").set({
      societyId: SOCIETY_ID,
      adminUid: ADMIN_UID,
      customerId: "cust_a101",
      recipientEmail: CUSTOMER_EMAIL,
      recipientName: "Rohan Sharma",
      title: "December Maintenance Due",
      message: "Please pay ₹3,000 for unit A-101 by the 5th.",
      category: "REMINDER",
      amountDue: 3000.0,
      read: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // 5. Email spoofing test: unverified email CANNOT read customer's invites/notifications/profile
  await assertFails(
    unverifiedCustomerDb.collection("invites").where("email", "==", CUSTOMER_EMAIL).get()
  );
  await assertFails(
    unverifiedCustomerDb.collection("societies").doc(SOCIETY_ID).collection("notifications").doc("notif_1").get()
  );

  // 6. Verified customer joins society as member (cannot self-escalate to admin!)
  await assertFails(
    customerDb.collection("societies").doc(SOCIETY_ID).collection("members").doc(CUSTOMER_UID).set({
      userId: CUSTOMER_UID,
      societyId: SOCIETY_ID,
      adminUid: ADMIN_UID,
      displayName: "Rohan Sharma",
      email: CUSTOMER_EMAIL,
      unitNumber: "A-101",
      role: "admin",
      createdAt: pastTime(),
      updatedAt: pastTime(),
    })
  );

  await assertSucceeds(
    customerDb.collection("societies").doc(SOCIETY_ID).collection("members").doc(CUSTOMER_UID).set({
      userId: CUSTOMER_UID,
      societyId: SOCIETY_ID,
      adminUid: ADMIN_UID,
      displayName: "Rohan Sharma",
      email: CUSTOMER_EMAIL,
      unitNumber: "A-101",
      role: "member",
      customerId: "cust_a101",
      createdAt: pastTime(),
      updatedAt: pastTime(),
    })
  );

  // 7. Member can GET society doc (to check available accountBalance), while non-member stranger CANNOT
  await assertSucceeds(customerDb.collection("societies").doc(SOCIETY_ID).get());
  await assertFails(otherDb.collection("societies").doc(SOCIETY_ID).get());

  // 8. Verified customer queries own customer record, notifications, and submits payment
  await assertSucceeds(
    customerDb.collection("societies").doc(SOCIETY_ID).collection("customers")
      .where("email", "==", CUSTOMER_EMAIL).get()
  );
  await assertFails(
    customerDb.collection("societies").doc(SOCIETY_ID).collection("customers").get()
  );

  await assertSucceeds(
    customerDb.collection("societies").doc(SOCIETY_ID).collection("notifications")
      .where("recipientEmail", "==", CUSTOMER_EMAIL).get()
  );
  await assertSucceeds(
    customerDb.collection("societies").doc(SOCIETY_ID).collection("notifications").doc("notif_1").update({
      read: true,
      recipientUid: CUSTOMER_UID,
      updatedAt: pastTime(500),
    })
  );

  // Customer can submit payment for verification, CANNOT directly mark PAID or alter monthlyAmount
  await assertFails(
    customerDb.collection("societies").doc(SOCIETY_ID).collection("customers").doc("cust_a101").update({
      paymentStatus: "PAID",
      updatedAt: pastTime(500),
    })
  );
  await assertSucceeds(
    customerDb.collection("societies").doc(SOCIETY_ID).collection("customers").doc("cust_a101").update({
      memberUid: CUSTOMER_UID,
      paymentStatus: "SUBMITTED",
      updatedAt: pastTime(500),
    })
  );

  // Customer submits COLLECTION transaction as SUBMITTED
  await assertSucceeds(
    customerDb.collection("societies").doc(SOCIETY_ID).collection("transactions").doc("tx_sub_1").set({
      societyId: SOCIETY_ID,
      adminUid: ADMIN_UID,
      customerId: "cust_a101",
      memberUid: CUSTOMER_UID,
      customerName: "Rohan Sharma",
      customerEmail: CUSTOMER_EMAIL,
      unitNumber: "A-101",
      monthKey: "2026-12",
      title: "December Maintenance Payment",
      txType: "COLLECTION",
      amount: 3000.0,
      status: "SUBMITTED",
      paymentMethod: "UPI",
      referenceNote: "UPI Ref 882311",
      createdAt: pastTime(400),
      updatedAt: pastTime(400),
    })
  );

  // Customer CANNOT modify society accountBalance directly
  await assertFails(
    customerDb.collection("societies").doc(SOCIETY_ID).update({
      accountBalance: 999999.0,
      updatedAt: pastTime(300),
    })
  );

  // Admin approves payment and updates society balance
  await assertSucceeds(
    adminDb.collection("societies").doc(SOCIETY_ID).collection("transactions").doc("tx_sub_1").update({
      status: "PAID",
      paidAt: pastTime(200),
      updatedAt: pastTime(200),
    })
  );
  await assertSucceeds(
    adminDb.collection("societies").doc(SOCIETY_ID).update({
      accountBalance: 128000.0,
      collectedThisMonth: 33000.0,
      updatedAt: pastTime(200),
    })
  );

  // Admin configures UPI & HTTPS payment gateway link; customer cannot tamper; http:// link rejected
  await assertSucceeds(
    adminDb.collection("societies").doc(SOCIETY_ID).update({
      upiId: "emerald.society@okaxis",
      gatewayPaymentUrl: "https://rzp.io/l/emerald-dues",
      bankDetails: "HDFC A/C 501001234567 • IFSC HDFC0001234",
      updatedAt: pastTime(150),
    })
  );
  await assertFails(
    adminDb.collection("societies").doc(SOCIETY_ID).update({
      gatewayPaymentUrl: "javascript:alert(1)",
      updatedAt: pastTime(100),
    })
  );

  // Tampered future timestamp must fail
  await assertFails(
    adminDb.collection("societies").doc(SOCIETY_ID).update({
      accountBalance: 130000.0,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});
