const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_rani_1";
const BOB_UID = "bob_rani_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated user cannot read or write rani_tasks", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("rani_tasks").get());
  await assertFails(
    unauthDb.collection("rani_tasks").doc("task_1").set({
      userId: ALICE_UID,
      prompt: "Make a poster",
      selectedEngine: "image_studio",
      status: "pending",
      requiresApproval: false,
      seenByUser: false,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create pending task, transition running -> done, and mark seenByUser", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("rani_tasks").doc("task_01").set({
      userId: ALICE_UID,
      prompt: "Create a mountain sunset wallpaper",
      selectedEngine: "image_studio",
      status: "pending",
      requiresApproval: false,
      seenByUser: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("rani_tasks").doc("task_01").update({
      status: "running",
      serverUsed: "pollinations",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("rani_tasks").doc("task_01").update({
      status: "done",
      resultType: "image",
      resultSummary: "Mountain sunset wallpaper ready.",
      resultUrl: "https://image.pollinations.ai/prompt/mountain%20sunset",
      seenByUser: false,
      updatedAt: new Date(Date.now() - 1000),
      completedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state lock: cannot rewrite result/status after done
  await assertFails(
    aliceDb.collection("rani_tasks").doc("task_01").update({
      status: "pending",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Allowed terminal update: mark seenByUser true
  await assertSucceeds(
    aliceDb.collection("rani_tasks").doc("task_01").update({
      seenByUser: true,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Rejects non-pending create, future timestamp, ghost field, and @DocumentId id field", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Cannot create directly as done
  await assertFails(
    aliceDb.collection("rani_tasks").doc("task_bad_status").set({
      userId: ALICE_UID,
      prompt: "Fake done",
      selectedEngine: "general_worker",
      status: "done",
      requiresApproval: false,
      seenByUser: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("rani_tasks").doc("task_future").set({
      userId: ALICE_UID,
      prompt: "Future clock",
      selectedEngine: "general_worker",
      status: "pending",
      requiresApproval: false,
      seenByUser: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: now,
    })
  );

  // Ghost field rejected
  await assertFails(
    aliceDb.collection("rani_tasks").doc("task_ghost").set({
      userId: ALICE_UID,
      prompt: "Inject field",
      selectedEngine: "general_worker",
      status: "pending",
      requiresApproval: false,
      seenByUser: false,
      isAdmin: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Stored `id` field rejected (matches @DocumentId invariant)
  await assertFails(
    aliceDb.collection("rani_tasks").doc("task_with_id").set({
      id: "task_with_id",
      userId: ALICE_UID,
      prompt: "Should not store id",
      selectedEngine: "general_worker",
      status: "pending",
      requiresApproval: false,
      seenByUser: false,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Cross-user isolation and filtered list queries", async () => {
  const created = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("rani_tasks").doc("bob_task").set({
      userId: BOB_UID,
      prompt: "Bob private task",
      selectedEngine: "docs_coach",
      status: "pending",
      requiresApproval: false,
      seenByUser: false,
      createdAt: created,
      updatedAt: created,
    });
    await context.firestore().collection("rani_tasks").doc("alice_task").set({
      userId: ALICE_UID,
      prompt: "Alice task",
      selectedEngine: "google_search",
      status: "pending",
      requiresApproval: false,
      seenByUser: false,
      createdAt: created,
      updatedAt: created,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("rani_tasks").doc("bob_task").get());
  await assertFails(
    aliceDb.collection("rani_tasks").doc("bob_task").update({
      seenByUser: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(aliceDb.collection("rani_tasks").doc("bob_task").delete());

  // Filtered query matching Kotlin repository succeeds
  await assertSucceeds(
    aliceDb.collection("rani_tasks").where("userId", "==", ALICE_UID).get()
  );

  // Unfiltered query rejected
  await assertFails(aliceDb.collection("rani_tasks").get());
});
