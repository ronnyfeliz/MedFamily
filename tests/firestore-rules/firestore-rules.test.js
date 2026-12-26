const { describe, it, before, after, beforeEach } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds
} = require('@firebase/rules-unit-testing');
const {
  doc,
  getDoc,
  setDoc,
  updateDoc,
  deleteDoc,
  collection,
  query,
  where,
  getDocs,
  deleteField,
  writeBatch,
  runTransaction,
  serverTimestamp,
  Timestamp
} = require('firebase/firestore');

const PROJECT_ID = 'medfamily-rules-test';
const RULES_PATH = path.resolve(__dirname, '../../firestore.rules');

let testEnv;

async function seedBaseData() {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();

    // Families
    await setDoc(doc(db, 'families', 'fam_A'), {
      familyId: 'fam_A',
      name: 'Familia A',
      createdBy: 'ownerA',
      ownerId: 'ownerA',
      deleted: false,
      chatActive: true,
      maxMembers: 10,
      activeMemberCount: 6
    });
    await setDoc(doc(db, 'families', 'fam_B'), {
      familyId: 'fam_B',
      name: 'Familia B',
      createdBy: 'outsiderB',
      ownerId: 'outsiderB',
      deleted: false,
      chatActive: true,
      maxMembers: 10,
      activeMemberCount: 1
    });

    // Members of fam_A (specifically test permissions: null case!)
    await setDoc(doc(db, 'families', 'fam_A', 'members', 'ownerA'), {
      uid: 'ownerA',
      role: 'admin',
      name: 'Owner A',
      permissions: null
    });
    await setDoc(doc(db, 'families', 'fam_A', 'members', 'adminA'), {
      uid: 'adminA',
      role: 'admin',
      name: 'Admin A',
      permissions: null
    });
    await setDoc(doc(db, 'families', 'fam_A', 'members', 'cuidadorNullPermsA'), {
      uid: 'cuidadorNullPermsA',
      role: 'cuidador',
      name: 'Cuidador Legacy',
      permissions: null
    });
    await setDoc(doc(db, 'families', 'fam_A', 'members', 'cuidadorStockA'), {
      uid: 'cuidadorStockA',
      role: 'cuidador',
      name: 'Cuidador Stock',
      permissions: {
        medView: true,
        treatView: true,
        treatViewHistory: true,
        stockView: true,
        stockViewMovements: false,
        stockCreateProduct: true,
        stockEditProduct: true,
        stockDeleteProduct: false,
        stockIncrease: true,
        stockDecrease: true,
        stockRegisterIn: true,
        stockRegisterOut: true,
        stockAdjustQuantities: false,
        chatParticipate: true
      }
    });
    await setDoc(doc(db, 'families', 'fam_A', 'members', 'readerA'), {
      uid: 'readerA',
      role: 'readonly',
      name: 'Reader A',
      permissions: {
        medView: true,
        treatView: true,
        stockView: true,
        stockViewMovements: false,
        chatParticipate: false
      }
    });
    await setDoc(doc(db, 'families', 'fam_A', 'members', 'suspendedA'), {
      uid: 'suspendedA',
      role: 'cuidador',
      name: 'Suspended A',
      permissionsSuspended: true,
      suspendedUntil: 0,
      permissions: {
        stockAdjustQuantities: true,
        chatParticipate: true
      }
    });

    // Member of fam_B
    await setDoc(doc(db, 'families', 'fam_B', 'members', 'outsiderB'), {
      uid: 'outsiderB',
      role: 'admin',
      name: 'Outsider B',
      permissions: null
    });

    // Dual-role member: admin in fam_A, readonly in fam_B
    await setDoc(doc(db, 'families', 'fam_A', 'members', 'dualRoleUser'), {
      uid: 'dualRoleUser',
      role: 'admin',
      name: 'Dual Role',
      permissions: null
    });
    await setDoc(doc(db, 'families', 'fam_B', 'members', 'dualRoleUser'), {
      uid: 'dualRoleUser',
      role: 'readonly',
      name: 'Dual Role',
      permissions: { medView: true, stockView: true, chatParticipate: false }
    });

    // Personal Medication + Personal Treatment of ownerA (shared patientId = paciente_principal!)
    await setDoc(doc(db, 'medications', 'med_personal_A'), {
      medicationId: 'med_personal_A',
      patientId: 'paciente_principal',
      familyId: '',
      userId: 'ownerA',
      nombre: 'Losartan Personal',
      activo: true,
      stockDisponible: true,
      tipo: 'pastilla',
      stockCantidad: 20,
      createdAt: 1000
    });

    // Family A Active & Suspended Treatments + Medications
    await setDoc(doc(db, 'treatments', 'treat_A_active'), {
      treatmentId: 'treat_A_active',
      familyId: 'fam_A',
      userId: 'ownerA',
      ownerId: 'ownerA',
      createdBy: 'ownerA',
      patientId: 'paciente_principal',
      nombre: 'Tratamiento A Activo',
      estado: 'Activo'
    });
    await setDoc(doc(db, 'treatments', 'treat_A_paused'), {
      treatmentId: 'treat_A_paused',
      familyId: 'fam_A',
      userId: 'ownerA',
      ownerId: 'ownerA',
      createdBy: 'ownerA',
      patientId: 'paciente_principal',
      nombre: 'Tratamiento A Pausado',
      estado: 'Suspendido'
    });
    await setDoc(doc(db, 'medications', 'med_fam_A'), {
      medicationId: 'med_fam_A',
      patientId: 'paciente_principal',
      familyId: 'fam_A',
      userId: 'ownerA',
      nombre: 'Vitamina B12 Fam A',
      activo: true,
      stockDisponible: true,
      tipo: 'pastilla',
      stockCantidad: 15,
      createdAt: 1000
    });
    await setDoc(doc(db, 'treatment_medications', 'tm_fam_A_active'), {
      medicationId: 'tm_fam_A_active',
      familyId: 'fam_A',
      treatmentId: 'treat_A_active',
      userId: 'ownerA',
      nombre: 'Levodopa',
      stockActual: 30,
      stockMinimo: 5,
      archived: false
    });
    await setDoc(doc(db, 'treatment_medications', 'tm_fam_A_paused'), {
      medicationId: 'tm_fam_A_paused',
      familyId: 'fam_A',
      treatmentId: 'treat_A_paused',
      userId: 'ownerA',
      nombre: 'Pramipexol',
      stockActual: 10,
      stockMinimo: 2,
      archived: false
    });
    await setDoc(doc(db, 'treatment_medications', 'med_fam_A'), {
      medicationId: 'med_fam_A',
      familyId: 'fam_A',
      treatmentId: 'treat_A_active',
      userId: 'ownerA',
      nombre: 'Vitamina B12 Fam A',
      stockActual: 15,
      stockMinimo: 5,
      archived: false
    });
  });
}

describe('Firestore Security Rules - Stock & Chat Familiar', () => {
  before(async () => {
    testEnv = await initializeTestEnvironment({
      projectId: PROJECT_ID,
      firestore: {
        rules: fs.readFileSync(RULES_PATH, 'utf8'),
        host: '127.0.0.1',
        port: 8189
      }
    });
  });

  after(async () => {
    if (testEnv) await testEnv.cleanup();
  });

  beforeEach(async () => {
    await testEnv.clearFirestore();
    await seedBaseData();
  });

  it('denies unauthenticated access to stock, notifications, and chat', async () => {
    const anonDb = testEnv.unauthenticatedContext().firestore();
    await assertFails(getDoc(doc(anonDb, 'medications', 'med_fam_A')));
    await assertFails(getDoc(doc(anonDb, 'family_chats', 'fam_A')));
    await assertFails(setDoc(doc(anonDb, 'notifications', 'n_anon'), {
      id: 'n_anon', userId: 'anon', familyId: '', mensaje: 'x', leido: false
    }));
  });

  it('allows owner personal standalone medication CRUD, schedules, and stock movements while blocking other users', async () => {
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    const outsiderDb = testEnv.authenticatedContext('outsiderB').firestore();

    // Scoped personal query passes
    await assertSucceeds(getDocs(query(
      collection(ownerDb, 'medications'),
      where('patientId', '==', 'paciente_principal'),
      where('familyId', '==', ''),
      where('userId', '==', 'ownerA'),
      where('activo', '==', true)
    )));

    // Schedule for personal standalone medication (not in treatment_medications!) passes
    await assertSucceeds(setDoc(doc(ownerDb, 'medication_schedule', 'sched_personal_1'), {
      scheduleId: 'sched_personal_1',
      medicationId: 'med_personal_A',
      familyId: '',
      horaProgramada: '08:00',
      ventanaFin: '09:00',
      dosis: 1
    }));

    // Stock movement for personal standalone medication (treatmentId == "") passes
    await assertSucceeds(setDoc(doc(ownerDb, 'stock_movements', 'mov_personal_1'), {
      movementId: 'mov_personal_1',
      familyId: '',
      treatmentId: '',
      medicationId: 'med_personal_A',
      medicationName: 'Losartan Personal',
      accion: 'ajuste_manual',
      cantidadModificada: 25,
      userId: 'ownerA'
    }));

    // Outsider B cannot read/query/modify ownerA's personal meds or movements
    await assertFails(getDoc(doc(outsiderDb, 'medications', 'med_personal_A')));
    await assertFails(getDoc(doc(outsiderDb, 'stock_movements', 'mov_personal_1')));
    await assertFails(updateDoc(doc(outsiderDb, 'medications', 'med_personal_A'), {
      stockCantidad: 0, stockDisponible: false
    }));
  });

  it('enforces multi-family isolation across fam_A and fam_B for stock and treatments', async () => {
    const outsiderDb = testEnv.authenticatedContext('outsiderB').firestore();

    await assertFails(getDoc(doc(outsiderDb, 'medications', 'med_fam_A')));
    await assertFails(getDoc(doc(outsiderDb, 'treatment_medications', 'tm_fam_A_active')));
    await assertFails(getDocs(query(
      collection(outsiderDb, 'medications'),
      where('patientId', '==', 'paciente_principal'),
      where('familyId', '==', 'fam_A'),
      where('activo', '==', true)
    )));
    await assertFails(updateDoc(doc(outsiderDb, 'medications', 'med_fam_A'), {
      stockCantidad: 99, stockDisponible: true
    }));
  });

  it('allows family cuidador (both permissions:null and granular stock permissions) to execute full Stock CRUD, paused-treatment stock updates, and notifications', async () => {
    const cuidadorNullDb = testEnv.authenticatedContext('cuidadorNullPermsA').firestore();
    const cuidadorStockDb = testEnv.authenticatedContext('cuidadorStockA').firestore();
    const adminDb = testEnv.authenticatedContext('adminA').firestore();

    // Cuidador with permissions: null creates medication & schedule
    await assertSucceeds(setDoc(doc(cuidadorNullDb, 'medications', 'med_new_A'), {
      medicationId: 'med_new_A',
      patientId: 'paciente_principal',
      familyId: 'fam_A',
      userId: 'cuidadorNullPermsA',
      nombre: 'Omeprazol',
      activo: true,
      stockDisponible: true,
      stockCantidad: 12
    }));

    // Granular stock cuidador (stockAdjustQuantities=false, stockIncrease=true) increases stock on ACTIVE and PAUSED treatments
    await assertSucceeds(updateDoc(doc(cuidadorStockDb, 'medications', 'med_fam_A'), {
      stockCantidad: 30,
      stockDisponible: true
    }));
    await assertSucceeds(updateDoc(doc(cuidadorStockDb, 'treatment_medications', 'tm_fam_A_active'), {
      stockActual: 40
    }));
    await assertSucceeds(updateDoc(doc(cuidadorStockDb, 'treatment_medications', 'tm_fam_A_paused'), {
      stockActual: 20
    }));

    // Stock movements write & read (treatViewHistory:true grants movement read)
    await assertSucceeds(setDoc(doc(cuidadorStockDb, 'stock_movements', 'mov_fam_A_1'), {
      movementId: 'mov_fam_A_1',
      familyId: 'fam_A',
      treatmentId: 'treat_A_paused',
      medicationId: 'tm_fam_A_paused',
      medicationName: 'Pramipexol',
      accion: 'ajuste_manual',
      cantidadModificada: 20,
      userId: 'cuidadorStockA'
    }));
    await assertSucceeds(getDocs(query(
      collection(cuidadorStockDb, 'stock_movements'),
      where('treatmentId', '==', 'treat_A_paused'),
      where('familyId', '==', 'fam_A')
    )));

    // Notification emitted by stock cuidador succeeds
    await assertSucceeds(setDoc(doc(cuidadorStockDb, 'notifications', 'notif_stock_1'), {
      id: 'notif_stock_1',
      userId: 'ownerA',
      familyId: 'fam_A',
      mensaje: 'Cuidador Stock repuso Vitamina B12',
      leido: false
    }));

    // Admin unlinking treatment_medication preserves standalone medication with 5 fields
    await assertSucceeds(updateDoc(doc(adminDb, 'medications', 'med_fam_A'), {
      activo: true,
      deletedAt: null,
      deletedBy: '',
      stockCantidad: 15,
      stockDisponible: true
    }));
    await assertSucceeds(updateDoc(doc(adminDb, 'treatment_medications', 'med_fam_A'), {
      archived: true,
      deletedAt: 123456,
      deletedBy: 'adminA'
    }));
  });

  it('blocks read-only and suspended members from modifying Stock', async () => {
    const readerDb = testEnv.authenticatedContext('readerA').firestore();
    const suspendedDb = testEnv.authenticatedContext('suspendedA').firestore();

    await assertSucceeds(getDoc(doc(readerDb, 'medications', 'med_fam_A')));
    await assertFails(updateDoc(doc(readerDb, 'medications', 'med_fam_A'), {
      stockCantidad: 5, stockDisponible: true
    }));
    await assertFails(updateDoc(doc(readerDb, 'treatment_medications', 'tm_fam_A_active'), {
      stockActual: 5
    }));
    await assertFails(updateDoc(doc(suspendedDb, 'medications', 'med_fam_A'), {
      stockCantidad: 5, stockDisponible: true
    }));
  });

  it('supports Chat Familiar creation & messaging even when family_chats doc does not exist yet or permissions:null', async () => {
    const cuidadorNullDb = testEnv.authenticatedContext('cuidadorNullPermsA').firestore();
    const cuidadorStockDb = testEnv.authenticatedContext('cuidadorStockA').firestore();
    const adminDb = testEnv.authenticatedContext('adminA').firestore();
    const readerDb = testEnv.authenticatedContext('readerA').firestore();
    const suspendedDb = testEnv.authenticatedContext('suspendedA').firestore();
    const outsiderDb = testEnv.authenticatedContext('outsiderB').firestore();

    // 1. Send message BEFORE family_chats/fam_A document exists!
    await assertSucceeds(setDoc(doc(cuidadorNullDb, 'family_chats', 'fam_A', 'messages', 'msg_1'), {
      messageId: 'msg_1',
      familyId: 'fam_A',
      senderId: 'cuidadorNullPermsA',
      senderName: 'Cuidador Legacy',
      type: 'TEXT',
      text: 'Hola familia',
      createdAt: Date.now(),
      deletedForAll: false
    }));

    // 2. Initialize family_chats/fam_A with realistic negative timezone (-240) and defaults
    await assertSucceeds(setDoc(doc(cuidadorNullDb, 'family_chats', 'fam_A'), {
      familyId: 'fam_A',
      familyName: 'Familia A',
      adminOnly: false,
      chatPausedByAdmin: false,
      allowMemberPin: true,
      allowMemberPolls: true,
      autoScheduleEnabled: false,
      autoSchedulePaused: false,
      scheduleTimezoneOffsetMinutes: -240,
      closedWritePolicy: 'NO_ONE',
      manualOverrideMode: 'NONE',
      manualOverrideUntilMillis: null,
      lastMessageText: 'Hola familia',
      lastMessageAt: 1000,
      lastMessageSenderName: 'Cuidador Legacy',
      updatedAt: 1000
    }));

    // 3. Another member posts text + updates chat summary + reacts + acknowledges read/delivered
    await assertSucceeds(setDoc(doc(cuidadorStockDb, 'family_chats', 'fam_A', 'messages', 'msg_2'), {
      messageId: 'msg_2',
      familyId: 'fam_A',
      senderId: 'cuidadorStockA',
      senderName: 'Cuidador Stock',
      type: 'TEXT',
      text: 'Todo bien por aqui',
      createdAt: Date.now(),
      deletedForAll: false
    }));
    await assertSucceeds(updateDoc(doc(cuidadorStockDb, 'family_chats', 'fam_A'), {
      lastMessageText: 'Todo bien por aqui',
      lastMessageAt: 2000,
      lastMessageSenderName: 'Cuidador Stock',
      updatedAt: 2000
    }));
    await assertSucceeds(updateDoc(doc(cuidadorStockDb, 'family_chats', 'fam_A', 'messages', 'msg_1'), {
      'deliveredTo.cuidadorStockA': Date.now(),
      'readBy.cuidadorStockA': Date.now()
    }));
    await assertSucceeds(updateDoc(doc(cuidadorStockDb, 'family_chats', 'fam_A', 'messages', 'msg_1'), {
      reactions: { '👍': ['cuidadorStockA'] }
    }));

    // 4. Member presence & user_prefs
    await assertSucceeds(setDoc(doc(cuidadorNullDb, 'family_chats', 'fam_A', 'user_prefs', 'cuidadorNullPermsA'), {
      uid: 'cuidadorNullPermsA',
      familyId: 'fam_A',
      lastReadAt: Date.now()
    }));
    await assertSucceeds(setDoc(doc(cuidadorNullDb, 'family_chats', 'fam_A', 'presence', 'cuidadorNullPermsA'), {
      uid: 'cuidadorNullPermsA',
      familyId: 'fam_A',
      visibilityMode: 'ALL_FAMILIES',
      sessions: { dev1: Date.now() }
    }));

    // 5. Read-only and suspended members cannot post, outsider cannot read/post
    await assertSucceeds(getDocs(collection(readerDb, 'family_chats', 'fam_A', 'messages')));
    await assertFails(setDoc(doc(readerDb, 'family_chats', 'fam_A', 'messages', 'msg_ro'), {
      messageId: 'msg_ro',
      familyId: 'fam_A',
      senderId: 'readerA',
      type: 'TEXT',
      text: 'Intento escribir',
      createdAt: Date.now(),
      deletedForAll: false
    }));
    await assertFails(setDoc(doc(suspendedDb, 'family_chats', 'fam_A', 'messages', 'msg_susp'), {
      messageId: 'msg_susp',
      familyId: 'fam_A',
      senderId: 'suspendedA',
      type: 'TEXT',
      text: 'Suspendido',
      createdAt: Date.now(),
      deletedForAll: false
    }));
    await assertFails(getDoc(doc(outsiderDb, 'family_chats', 'fam_A')));
    await assertFails(getDocs(collection(outsiderDb, 'family_chats', 'fam_A', 'messages')));

    // 6. Closed chat override with ADMINS_ONLY allows admin, blocks cuidador
    await assertSucceeds(updateDoc(doc(adminDb, 'family_chats', 'fam_A'), {
      manualOverrideMode: 'MANUAL_CLOSED',
      manualOverrideUntilMillis: null,
      closedWritePolicy: 'ADMINS_ONLY'
    }));
    await assertFails(setDoc(doc(cuidadorNullDb, 'family_chats', 'fam_A', 'messages', 'msg_closed_mem'), {
      messageId: 'msg_closed_mem',
      familyId: 'fam_A',
      senderId: 'cuidadorNullPermsA',
      type: 'TEXT',
      text: 'Cerrado',
      createdAt: Date.now(),
      deletedForAll: false
    }));
    await assertSucceeds(setDoc(doc(adminDb, 'family_chats', 'fam_A', 'messages', 'msg_closed_adm'), {
      messageId: 'msg_closed_adm',
      familyId: 'fam_A',
      senderId: 'adminA',
      type: 'TEXT',
      text: 'Aviso de admin',
      createdAt: Date.now(),
      deletedForAll: false
    }));

    // 7. Polls, pinning, editing own message, deleteForAll by admin vs other member
    await assertSucceeds(updateDoc(doc(adminDb, 'family_chats', 'fam_A'), {
      manualOverrideMode: 'NONE',
      allowMemberPolls: true,
      allowMemberPin: true
    }));
    await assertSucceeds(setDoc(doc(cuidadorNullDb, 'family_chats', 'fam_A', 'messages', 'msg_poll'), {
      messageId: 'msg_poll',
      familyId: 'fam_A',
      senderId: 'cuidadorNullPermsA',
      type: 'POLL',
      text: 'Horario?',
      poll: { question: 'Horario?', options: [{ optionId: 'o1', label: '08:00', voterUids: [] }] },
      createdAt: Date.now(),
      deletedForAll: false
    }));
    await assertSucceeds(updateDoc(doc(cuidadorStockDb, 'family_chats', 'fam_A', 'messages', 'msg_poll'), {
      poll: { question: 'Horario?', options: [{ optionId: 'o1', label: '08:00', voterUids: ['cuidadorStockA'] }] }
    }));
    await assertSucceeds(updateDoc(doc(cuidadorStockDb, 'family_chats', 'fam_A', 'messages', 'msg_1'), {
      pinned: true,
      pinnedByUid: 'cuidadorStockA',
      pinnedByName: 'Cuidador Stock',
      pinnedAt: Date.now(),
      pinMode: 'PERMANENT',
      pinDurationSeconds: 0,
      pinExpiresAt: null
    }));
    await assertSucceeds(updateDoc(doc(cuidadorNullDb, 'family_chats', 'fam_A', 'messages', 'msg_1'), {
      text: 'Hola familia editado',
      edited: true,
      editedAt: Date.now(),
      editHistory: [],
      mentionedUserIds: [],
      mentionAll: false
    }));
    await assertFails(updateDoc(doc(cuidadorStockDb, 'family_chats', 'fam_A', 'messages', 'msg_1'), {
      deletedForAll: true,
      deletedByUid: 'cuidadorStockA',
      deletedByName: 'Cuidador Stock',
      deletedAt: Date.now(),
      text: ''
    }));
    await assertSucceeds(updateDoc(doc(adminDb, 'family_chats', 'fam_A', 'messages', 'msg_1'), {
      deletedForAll: true,
      deletedByUid: 'adminA',
      deletedByName: 'Admin A',
      deletedAt: Date.now(),
      text: ''
    }));

    // 8. Independent multi-family role check: dualRoleUser is admin in fam_A and readonly in fam_B; ownerA isolated from fam_B
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    const dualDb = testEnv.authenticatedContext('dualRoleUser').firestore();
    await assertSucceeds(updateDoc(doc(dualDb, 'medications', 'med_fam_A'), { stockCantidad: 19, stockDisponible: true }));
    await assertFails(setDoc(doc(dualDb, 'medications', 'med_fam_B_denied'), {
      medicationId: 'med_fam_B_denied', patientId: 'paciente_principal', familyId: 'fam_B', userId: 'dualRoleUser',
      nombre: 'Bloqueado', activo: true, stockDisponible: true, stockCantidad: 5
    }));
    await assertFails(setDoc(doc(dualDb, 'family_chats', 'fam_B', 'messages', 'msg_b_denied'), {
      messageId: 'msg_b_denied', familyId: 'fam_B', senderId: 'dualRoleUser', type: 'TEXT', text: 'x', createdAt: Date.now(), deletedForAll: false
    }));
    await assertFails(setDoc(doc(ownerDb, 'medications', 'med_fam_B_denied2'), {
      medicationId: 'med_fam_B_denied2', patientId: 'paciente_principal', familyId: 'fam_B', userId: 'ownerA',
      nombre: 'Bloqueado', activo: true, stockDisponible: true, stockCantidad: 1
    }));
  });

  it('enforces immutable Stock Movement audit log for ENTRADA/SALIDA/ELIMINACION and role permissions', async () => {
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    const adminDb = testEnv.authenticatedContext('adminA').firestore();
    const cuidadorStockDb = testEnv.authenticatedContext('cuidadorStockA').firestore();
    const readerDb = testEnv.authenticatedContext('readerA').firestore();
    const suspendedDb = testEnv.authenticatedContext('suspendedA').firestore();
    const outsiderDb = testEnv.authenticatedContext('outsiderB').firestore();

    // Owner creates personal ENTRADA movement
    await assertSucceeds(setDoc(doc(ownerDb, 'stock_movements', 'mov_personal_immutable'), {
      movementId: 'mov_personal_immutable',
      familyId: '',
      treatmentId: '',
      medicationId: 'med_personal_A',
      medicationName: 'Losartan Personal',
      tipoMovimiento: 'ENTRADA',
      accion: 'alta',
      cantidadModificada: 20,
      estadoAnterior: '0',
      estadoNuevo: '20',
      userId: 'ownerA'
    }));

    // Stock cuidador logs ENTRADA & SALIDA in fam_A
    await assertSucceeds(setDoc(doc(cuidadorStockDb, 'stock_movements', 'mov_in_1'), {
      movementId: 'mov_in_1',
      familyId: 'fam_A',
      treatmentId: '',
      medicationId: 'med_fam_A',
      medicationName: 'Vitamina B12 Fam A',
      tipoMovimiento: 'ENTRADA',
      accion: 'entrada',
      cantidadModificada: 10,
      estadoAnterior: '15',
      estadoNuevo: '25',
      userId: 'cuidadorStockA'
    }));
    await assertSucceeds(setDoc(doc(cuidadorStockDb, 'stock_movements', 'mov_out_1'), {
      movementId: 'mov_out_1',
      familyId: 'fam_A',
      treatmentId: 'treat_A_active',
      medicationId: 'tm_fam_A_active',
      medicationName: 'Levodopa',
      tipoMovimiento: 'SALIDA',
      accion: 'consumo',
      cantidadModificada: 2,
      estadoAnterior: '30',
      estadoNuevo: '28',
      userId: 'cuidadorStockA'
    }));

    // Admin archives med_fam_A and writes ELIMINACION audit movement; history remains readable
    await assertSucceeds(updateDoc(doc(adminDb, 'medications', 'med_fam_A'), {
      activo: false,
      deletedAt: 555555,
      deletedBy: 'adminA'
    }));
    await assertSucceeds(setDoc(doc(adminDb, 'stock_movements', 'mov_del_1'), {
      movementId: 'mov_del_1',
      familyId: 'fam_A',
      treatmentId: '',
      medicationId: 'med_fam_A',
      medicationName: 'Vitamina B12 Fam A',
      tipoMovimiento: 'ELIMINACION',
      accion: 'eliminacion',
      cantidadModificada: 25,
      estadoAnterior: '25',
      estadoNuevo: '0',
      userId: 'adminA'
    }));
    await assertSucceeds(getDoc(doc(cuidadorStockDb, 'stock_movements', 'mov_del_1')));
    await assertSucceeds(getDoc(doc(cuidadorStockDb, 'stock_movements', 'mov_in_1')));

    // Immutability: even admin and personal owner cannot update or delete historical movements
    await assertFails(updateDoc(doc(adminDb, 'stock_movements', 'mov_in_1'), {
      cantidadModificada: 999
    }));
    await assertFails(updateDoc(doc(ownerDb, 'stock_movements', 'mov_personal_immutable'), {
      tipoMovimiento: 'SALIDA'
    }));
    await assertFails(deleteDoc(doc(adminDb, 'stock_movements', 'mov_in_1')));
    await assertFails(deleteDoc(doc(ownerDb, 'stock_movements', 'mov_personal_immutable')));

    // Anti-spoofing & strict permission isolation
    await assertFails(setDoc(doc(cuidadorStockDb, 'stock_movements', 'mov_spoof'), {
      movementId: 'mov_spoof',
      familyId: 'fam_A',
      treatmentId: '',
      medicationId: 'med_fam_A',
      tipoMovimiento: 'ENTRADA',
      accion: 'entrada',
      cantidadModificada: 1,
      userId: 'adminA'
    }));
    await assertFails(getDocs(query(
      collection(readerDb, 'stock_movements'),
      where('familyId', '==', 'fam_A')
    )));
    await assertFails(getDoc(doc(suspendedDb, 'stock_movements', 'mov_in_1')));
    await assertFails(getDoc(doc(outsiderDb, 'stock_movements', 'mov_in_1')));
  });

  it('persists off-schedule taken justification (razon) in medication_log with role isolation', async () => {
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    const cuidadorNullDb = testEnv.authenticatedContext('cuidadorNullPermsA').firestore();
    const readerDb = testEnv.authenticatedContext('readerA').firestore();
    const outsiderDb = testEnv.authenticatedContext('outsiderB').firestore();

    // Seed pending log for active treatment treat_A_active (within 24h using UTC-4)
    const offSchedMs = Math.floor((Date.now() - 3600000) / 60000) * 60000;
    const offLocal = new Date(offSchedMs - 240 * 60000);
    const offFecha = `${offLocal.getUTCFullYear()}-${String(offLocal.getUTCMonth() + 1).padStart(2, '0')}-${String(offLocal.getUTCDate()).padStart(2, '0')}`;
    const offHora = `${String(offLocal.getUTCHours()).padStart(2, '0')}:${String(offLocal.getUTCMinutes()).padStart(2, '0')}`;
    await assertSucceeds(setDoc(doc(ownerDb, 'medication_log', 'log_off_1'), {
      logId: 'log_off_1',
      medicationId: 'tm_fam_A_active',
      scheduleId: 'sch_1',
      treatmentId: 'treat_A_active',
      familyId: 'fam_A',
      fecha: offFecha,
      horaProgramada: offHora,
      ventanaFin: '23:59',
      estado: 'pendiente',
      fueraDeHorario: false,
      userId: 'ownerA',
      scheduledAtMillis: offSchedMs
    }));

    // Authorized cuidador CANNOT mark taken outside schedule without or with blank reason
    await assertFails(updateDoc(doc(cuidadorNullDb, 'medication_log', 'log_off_1'), {
      estado: 'tomado',
      horaReal: '11:40',
      userId: 'cuidadorNullPermsA',
      fueraDeHorario: true,
      razon: null
    }));
    await assertFails(updateDoc(doc(cuidadorNullDb, 'medication_log', 'log_off_1'), {
      estado: 'tomado',
      horaReal: '11:40',
      userId: 'cuidadorNullPermsA',
      fueraDeHorario: true,
      razon: '   '
    }));

    // Authorized cuidador marks taken outside schedule with mandatory reason
    await assertSucceeds(updateDoc(doc(cuidadorNullDb, 'medication_log', 'log_off_1'), {
      estado: 'tomado',
      horaReal: '11:40',
      userId: 'cuidadorNullPermsA',
      fueraDeHorario: true,
      razon: 'Olvidó la dosis matutina tras consulta médica'
    }));

    // Read-only member and outsider cannot mark taken or overwrite justification
    await assertFails(updateDoc(doc(readerDb, 'medication_log', 'log_off_1'), {
      razon: 'Alterado sin permiso'
    }));
    await assertFails(updateDoc(doc(outsiderDb, 'medication_log', 'log_off_1'), {
      estado: 'tomado',
      razon: 'Externo'
    }));
  });

  it('locks down login_attempts from direct client reads and writes', async () => {
    const anonDb = testEnv.unauthenticatedContext().firestore();
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), 'login_attempts', 'hash_user_1'), {
        failedCount: 5,
        lockedUntilEpochMs: Date.now() + 180000
      });
    });

    await assertFails(getDoc(doc(anonDb, 'login_attempts', 'hash_user_1')));
    await assertFails(getDoc(doc(ownerDb, 'login_attempts', 'hash_user_1')));
    await assertFails(setDoc(doc(anonDb, 'login_attempts', 'hash_user_1'), { failedCount: 0 }));
    await assertFails(deleteDoc(doc(ownerDb, 'login_attempts', 'hash_user_1')));
  });

  it('enforces granular chat group permissions and isolates hidden_messages per user', async () => {
    const adminDb = testEnv.authenticatedContext('adminA').firestore();
    const memberDb = testEnv.authenticatedContext('cuidadorStockA').firestore();
    const otherMemberDb = testEnv.authenticatedContext('cuidadorNullPermsA').firestore();

    await assertSucceeds(setDoc(doc(adminDb, 'family_chats', 'fam_A'), {
      familyId: 'fam_A',
      familyName: 'Familia A',
      groupDescription: 'Chat inicial',
      photoUrl: '',
      adminOnly: false,
      chatPausedByAdmin: false,
      allowMemberPin: true,
      allowMemberUnpin: false,
      allowMemberEditGroupInfo: false,
      allowMemberManageParticipants: false,
      allowMemberChangeGroupPhoto: false,
      allowMemberManageStarred: false,
      updatedAt: 100
    }));

    await assertSucceeds(setDoc(doc(adminDb, 'family_chats', 'fam_A', 'messages', 'msg_perm_1'), {
      messageId: 'msg_perm_1',
      familyId: 'fam_A',
      senderId: 'adminA',
      type: 'TEXT',
      text: 'Mensaje para pruebas de permisos',
      createdAt: 100,
      pinned: false,
      starred: false,
      deletedForAll: false
    }));

    // Non-admin CANNOT change group permissions on family_chats
    await assertFails(updateDoc(doc(memberDb, 'family_chats', 'fam_A'), {
      allowMemberUnpin: true
    }));

    // Pin allowed when allowMemberPin=true, Unpin DENIED when allowMemberUnpin=false
    await assertSucceeds(updateDoc(doc(memberDb, 'family_chats', 'fam_A', 'messages', 'msg_perm_1'), {
      pinned: true,
      pinnedByUid: 'cuidadorStockA',
      pinnedByName: 'Cuidador Stock',
      pinnedAt: 200,
      pinMode: 'PERMANENT',
      pinDurationSeconds: 0,
      pinExpiresAt: null
    }));
    await assertFails(updateDoc(doc(memberDb, 'family_chats', 'fam_A', 'messages', 'msg_perm_1'), {
      pinned: false,
      pinnedByUid: '',
      pinnedByName: '',
      pinnedAt: 0,
      pinMode: 'PERMANENT',
      pinDurationSeconds: 0,
      pinExpiresAt: null
    }));

    // Non-admin DENIED starring, group photo, group info, participant removal when flags are false
    await assertFails(updateDoc(doc(memberDb, 'family_chats', 'fam_A', 'messages', 'msg_perm_1'), {
      starred: true,
      starredByUid: 'cuidadorStockA',
      starredByName: 'Cuidador Stock',
      starredAt: 210
    }));
    await assertFails(updateDoc(doc(memberDb, 'family_chats', 'fam_A'), {
      photoUrl: 'preset://ic_logo',
      updatedAt: 220
    }));
    await assertFails(updateDoc(doc(memberDb, 'families', 'fam_A'), {
      name: 'Nuevo nombre no autorizado',
      description: 'Sin permiso',
      updatedAt: 225
    }));
    await assertFails(deleteDoc(doc(memberDb, 'families', 'fam_A', 'members', 'readerA')));

    // Admin enables remaining group permissions -> non-admin member now succeeds within allowed bounds
    await assertSucceeds(updateDoc(doc(adminDb, 'family_chats', 'fam_A'), {
      allowMemberUnpin: true,
      allowMemberManageStarred: true,
      allowMemberChangeGroupPhoto: true,
      allowMemberEditGroupInfo: true,
      allowMemberManageParticipants: true,
      updatedAt: 300
    }));

    await assertSucceeds(updateDoc(doc(memberDb, 'family_chats', 'fam_A', 'messages', 'msg_perm_1'), {
      pinned: false,
      pinnedByUid: '',
      pinnedByName: '',
      pinnedAt: 0,
      pinMode: 'PERMANENT',
      pinDurationSeconds: 0,
      pinExpiresAt: null
    }));
    await assertSucceeds(updateDoc(doc(memberDb, 'family_chats', 'fam_A', 'messages', 'msg_perm_1'), {
      starred: true,
      starredByUid: 'cuidadorStockA',
      starredByName: 'Cuidador Stock',
      starredAt: 310
    }));
    await assertSucceeds(updateDoc(doc(memberDb, 'family_chats', 'fam_A'), {
      photoUrl: 'preset://ic_logo',
      updatedAt: 320
    }));
    await assertSucceeds(updateDoc(doc(memberDb, 'family_chats', 'fam_A'), {
      groupDescription: 'Descripción propia del chat',
      updatedAt: 325
    }));
    // Even with allowMemberEditGroupInfo=true, non-admin CANNOT edit familyName in chat OR name/description in families!
    await assertFails(updateDoc(doc(memberDb, 'family_chats', 'fam_A'), {
      familyName: 'Nombre No Permitido',
      updatedAt: 326
    }));
    await assertFails(updateDoc(doc(memberDb, 'families', 'fam_A'), {
      name: 'Familia A Editada',
      description: 'Descripción no permitida a miembros',
      updatedAt: 330
    }));
    // Even with allowMemberEditGroupInfo=true, non-admin CANNOT alter createdBy/maxMembers!
    await assertFails(updateDoc(doc(memberDb, 'families', 'fam_A'), {
      maxMembers: 50
    }));
    // With allowMemberManageParticipants=true, non-admin can remove regular member but NOT owner/admin!
    await assertFails(deleteDoc(doc(memberDb, 'families', 'fam_A', 'members', 'adminA')));
    await assertSucceeds(deleteDoc(doc(memberDb, 'families', 'fam_A', 'members', 'readerA')));

    // Delete-for-me (hidden_messages) is strictly private per user UID
    await assertSucceeds(setDoc(doc(memberDb, 'family_chats', 'fam_A', 'user_prefs', 'cuidadorStockA', 'hidden_messages', 'msg_perm_1'), {
      messageId: 'msg_perm_1',
      familyId: 'fam_A',
      uid: 'cuidadorStockA',
      hiddenAt: 400
    }));
    await assertSucceeds(getDoc(doc(memberDb, 'family_chats', 'fam_A', 'user_prefs', 'cuidadorStockA', 'hidden_messages', 'msg_perm_1')));
    await assertFails(getDoc(doc(otherMemberDb, 'family_chats', 'fam_A', 'user_prefs', 'cuidadorStockA', 'hidden_messages', 'msg_perm_1')));
    await assertFails(getDoc(doc(adminDb, 'family_chats', 'fam_A', 'user_prefs', 'cuidadorStockA', 'hidden_messages', 'msg_perm_1')));
    await assertFails(setDoc(doc(otherMemberDb, 'family_chats', 'fam_A', 'user_prefs', 'cuidadorStockA', 'hidden_messages', 'msg_perm_2'), {
      messageId: 'msg_perm_2'
    }));
  });

  it('enforces self-key receipt updates, SYSTEM event integrity, and per-user chat archiving', async () => {
    const adminDb = testEnv.authenticatedContext('adminA').firestore();
    const memberDb = testEnv.authenticatedContext('cuidadorStockA').firestore();
    const otherMemberDb = testEnv.authenticatedContext('cuidadorNullPermsA').firestore();

    await assertSucceeds(setDoc(doc(adminDb, 'family_chats', 'fam_A'), {
      familyId: 'fam_A',
      familyName: 'Familia A',
      adminOnly: false,
      chatPausedByAdmin: false,
      allowMemberPin: true,
      allowMemberManageStarred: true,
      updatedAt: 100
    }));

    // Admin sends a normal message with explicit empty receipt maps
    await assertSucceeds(setDoc(doc(adminDb, 'family_chats', 'fam_A', 'messages', 'msg_rcpt_1'), {
      messageId: 'msg_rcpt_1',
      familyId: 'fam_A',
      senderId: 'adminA',
      type: 'TEXT',
      text: 'Confirmar dosis',
      createdAt: 100,
      recipientIds: ['ownerA', 'cuidadorStockA', 'cuidadorNullPermsA'],
      deliveredTo: {},
      readBy: {}
    }));

    // Recipient updates ONLY their own UID key in deliveredTo & readBy
    await assertSucceeds(updateDoc(doc(memberDb, 'family_chats', 'fam_A', 'messages', 'msg_rcpt_1'), {
      'deliveredTo.cuidadorStockA': 120,
      'readBy.cuidadorStockA': 130
    }));

    // Another member concurrently updates ONLY their own UID key without conflict
    await assertSucceeds(updateDoc(doc(otherMemberDb, 'family_chats', 'fam_A', 'messages', 'msg_rcpt_1'), {
      'deliveredTo.cuidadorNullPermsA': 140
    }));

    // Spoofing another user's receipt OR sender self-marking read MUST FAIL
    await assertFails(updateDoc(doc(memberDb, 'family_chats', 'fam_A', 'messages', 'msg_rcpt_1'), {
      'readBy.cuidadorNullPermsA': 999
    }));
    await assertFails(updateDoc(doc(adminDb, 'family_chats', 'fam_A', 'messages', 'msg_rcpt_1'), {
      'deliveredTo.cuidadorStockA': 999
    }));

    // SYSTEM event creation allowed for active participant & immutable afterwards
    await assertSucceeds(setDoc(doc(memberDb, 'family_chats', 'fam_A', 'messages', 'sys_ev_1'), {
      messageId: 'sys_ev_1',
      familyId: 'fam_A',
      senderId: 'cuidadorStockA',
      senderName: 'Cuidador Stock',
      type: 'SYSTEM',
      text: 'Cuidador Stock fijó un mensaje',
      systemAction: 'PIN_MESSAGE',
      createdAt: 200
    }));
    await assertFails(updateDoc(doc(adminDb, 'family_chats', 'fam_A', 'messages', 'sys_ev_1'), {
      text: 'Texto manipulado'
    }));
    await assertFails(updateDoc(doc(adminDb, 'family_chats', 'fam_A', 'messages', 'sys_ev_1'), {
      pinned: true
    }));

    // Per-user archiving in user_prefs/{uid}
    await assertSucceeds(setDoc(doc(memberDb, 'family_chats', 'fam_A', 'user_prefs', 'cuidadorStockA'), {
      uid: 'cuidadorStockA',
      familyId: 'fam_A',
      archived: true,
      archivedAt: 300,
      keepArchivedOnNewMessage: true
    }, { merge: true }));
    await assertFails(setDoc(doc(otherMemberDb, 'family_chats', 'fam_A', 'user_prefs', 'cuidadorStockA'), {
      archived: false
    }, { merge: true }));

    // mentionReadBy updates ONLY own UID, separated from readBy; message length limit & user chat media prefs
    await assertSucceeds(updateDoc(doc(memberDb, 'family_chats', 'fam_A', 'messages', 'msg_rcpt_1'), {
      'mentionReadBy.cuidadorStockA': 150
    }));
    await assertFails(updateDoc(doc(memberDb, 'family_chats', 'fam_A', 'messages', 'msg_rcpt_1'), {
      'mentionReadBy.cuidadorNullPermsA': 160
    }));

    // Excessive message text > 8000 bytes MUST be rejected by Firestore rules
    await assertFails(setDoc(doc(memberDb, 'family_chats', 'fam_A', 'messages', 'msg_too_long'), {
      messageId: 'msg_too_long',
      familyId: 'fam_A',
      senderId: 'cuidadorStockA',
      type: 'TEXT',
      text: 'x'.repeat(8001),
      createdAt: 400
    }));
    await assertSucceeds(setDoc(doc(memberDb, 'family_chats', 'fam_A', 'messages', 'msg_valid_len'), {
      messageId: 'msg_valid_len',
      familyId: 'fam_A',
      senderId: 'cuidadorStockA',
      type: 'TEXT',
      text: 'Hola familia',
      createdAt: 401
    }));

    // Per-user wallpaper in user_prefs/{uid} & media library in users/{uid}/chat_prefs/media_library
    await assertSucceeds(setDoc(doc(memberDb, 'family_chats', 'fam_A', 'user_prefs', 'cuidadorStockA'), {
      uid: 'cuidadorStockA',
      familyId: 'fam_A',
      wallpaperType: 'GRADIENT',
      wallpaperValue: 'grad_ocean_d'
    }, { merge: true }));
    await assertSucceeds(setDoc(doc(memberDb, 'users', 'cuidadorStockA', 'chat_prefs', 'media_library'), {
      updatedAt: 500,
      favorites: [{ id: 'f1', url: 'https://media.tenor.com/ok.gif' }]
    }));
    await assertFails(setDoc(doc(otherMemberDb, 'users', 'cuidadorStockA', 'chat_prefs', 'media_library'), {
      updatedAt: 501
    }));

    // New messages MUST NOT embed Base64 data:* URIs; only https:// or preset:// URLs allowed
    await assertFails(setDoc(doc(memberDb, 'family_chats', 'fam_A', 'messages', 'msg_data_pdf_blocked'), {
      messageId: 'msg_data_pdf_blocked',
      familyId: 'fam_A',
      senderId: 'cuidadorStockA',
      type: 'FILE',
      mediaUrl: 'data:application/pdf;base64,JVBERi0xLjQ=',
      createdAt: 600
    }));
    await assertFails(setDoc(doc(memberDb, 'family_chats', 'fam_A', 'messages', 'msg_data_img_blocked'), {
      messageId: 'msg_data_img_blocked',
      familyId: 'fam_A',
      senderId: 'cuidadorStockA',
      type: 'IMAGE',
      mediaUrl: 'data:image/jpeg;base64,/9j/4AAQ',
      createdAt: 601
    }));
    await assertSucceeds(setDoc(doc(memberDb, 'family_chats', 'fam_A', 'messages', 'msg_online_pdf_ok'), {
      messageId: 'msg_online_pdf_ok',
      familyId: 'fam_A',
      senderId: 'cuidadorStockA',
      type: 'FILE',
      mediaUrl: 'https://drive.google.com/file/d/abc123/view',
      mediaThumbnailUrl: '',
      mediaTitle: 'Informe.pdf',
      createdAt: 602
    }));
  });

  it('enforces multi-user security for GENERAL, TREATMENT, FAMILY_CHAT notes, revisions, and 30d trash', async () => {
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    const adminDb = testEnv.authenticatedContext('adminA').firestore();
    const memberDb = testEnv.authenticatedContext('cuidadorStockA').firestore();
    const outsiderDb = testEnv.authenticatedContext('outsiderB').firestore();

    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'treatments', 'treat_private_ownerA'), {
        treatmentId: 'treat_private_ownerA',
        familyId: '',
        userId: 'ownerA',
        ownerId: 'ownerA',
        createdBy: 'ownerA',
        nombre: 'Tratamiento Personal',
        estado: 'Activo'
      });
      await setDoc(doc(db, 'treatments', 'treat_finished_famA'), {
        treatmentId: 'treat_finished_famA',
        familyId: 'fam_A',
        userId: 'ownerA',
        ownerId: 'ownerA',
        createdBy: 'ownerA',
        nombre: 'Tratamiento Finalizado',
        estado: 'Finalizado'
      });
    });

    // 1. GENERAL note is strictly private to owner (family admins & members denied)
    await assertSucceeds(setDoc(doc(memberDb, 'notes', 'note_gen_1'), {
      noteId: 'note_gen_1',
      title: 'Pendientes personales',
      content: 'Revisar facturas',
      contextType: 'GENERAL',
      treatmentId: '',
      familyId: '',
      creatorUid: 'cuidadorStockA',
      privacyMode: 'PRIVATE_OWNER',
      allowedUserIds: [],
      status: 'ACTIVE',
      createdAt: 1000,
      updatedAt: 1000,
      version: 1
    }));
    await assertFails(getDoc(doc(adminDb, 'notes', 'note_gen_1')));
    await assertFails(getDoc(doc(ownerDb, 'notes', 'note_gen_1')));
    await assertFails(setDoc(doc(memberDb, 'notes', 'note_gen_illegal_public'), {
      noteId: 'note_gen_illegal_public',
      title: 'Publica ilegal',
      content: 'X',
      contextType: 'GENERAL',
      treatmentId: '',
      familyId: '',
      creatorUid: 'cuidadorStockA',
      privacyMode: 'FAMILY_PUBLIC',
      allowedUserIds: [],
      status: 'ACTIVE',
      createdAt: 1001,
      updatedAt: 1001,
      version: 1
    }));

    // 2. Private treatment blocks sharing & non-owner reads
    await assertFails(setDoc(doc(adminDb, 'notes', 'note_tr_priv_intruder'), {
      noteId: 'note_tr_priv_intruder',
      title: 'Intruso',
      content: 'X',
      contextType: 'TREATMENT',
      treatmentId: 'treat_private_ownerA',
      familyId: '',
      creatorUid: 'adminA',
      privacyMode: 'PRIVATE_OWNER',
      allowedUserIds: [],
      status: 'ACTIVE',
      createdAt: 1002,
      updatedAt: 1002,
      version: 1
    }));
    await assertSucceeds(setDoc(doc(ownerDb, 'notes', 'note_tr_priv_ok'), {
      noteId: 'note_tr_priv_ok',
      title: 'Evolución privada',
      content: 'Sin novedad',
      contextType: 'TREATMENT',
      treatmentId: 'treat_private_ownerA',
      familyId: '',
      creatorUid: 'ownerA',
      privacyMode: 'PRIVATE_OWNER',
      allowedUserIds: [],
      status: 'ACTIVE',
      createdAt: 1003,
      updatedAt: 1003,
      version: 1
    }));
    await assertFails(getDoc(doc(adminDb, 'notes', 'note_tr_priv_ok')));

    // 3. Family chat private note CANNOT be read even by family owner/admin!
    await assertSucceeds(setDoc(doc(memberDb, 'notes', 'note_chat_priv'), {
      noteId: 'note_chat_priv',
      title: 'Nota privada en chat',
      content: 'Recordatorio solo mio',
      contextType: 'FAMILY_CHAT',
      treatmentId: '',
      familyId: 'fam_A',
      creatorUid: 'cuidadorStockA',
      privacyMode: 'PRIVATE_OWNER',
      allowedUserIds: [],
      status: 'ACTIVE',
      createdAt: 1004,
      updatedAt: 1004,
      version: 1
    }));
    await assertFails(getDoc(doc(ownerDb, 'notes', 'note_chat_priv')));
    await assertFails(getDoc(doc(adminDb, 'notes', 'note_chat_priv')));

    // Custom visibility grants access only to selected users
    await assertSucceeds(setDoc(doc(ownerDb, 'notes', 'note_chat_custom'), {
      noteId: 'note_chat_custom',
      title: 'Custom chat',
      content: 'Solo cuidadorStockA',
      contextType: 'FAMILY_CHAT',
      treatmentId: '',
      familyId: 'fam_A',
      creatorUid: 'ownerA',
      privacyMode: 'FAMILY_CUSTOM',
      allowedUserIds: ['cuidadorStockA'],
      status: 'ACTIVE',
      createdAt: 1005,
      updatedAt: 1005,
      version: 1
    }));
    await assertSucceeds(getDoc(doc(memberDb, 'notes', 'note_chat_custom')));
    await assertFails(getDoc(doc(adminDb, 'notes', 'note_chat_custom')));
    await assertFails(getDoc(doc(outsiderDb, 'notes', 'note_chat_custom')));

    // Non-admin member cannot edit another member's chat note (author or admin only); admin can edit and trash
    await assertFails(updateDoc(doc(memberDb, 'notes', 'note_chat_custom'), {
      content: 'Intento editar por no-autor',
      updatedAt: 1009,
      version: 2
    }));
    await assertSucceeds(updateDoc(doc(ownerDb, 'notes', 'note_chat_custom'), {
      content: 'Editado por autor ownerA',
      updatedAt: 1010,
      version: 2
    }));

    // Positive trash + restore + revision write on treatment note by owner
    await assertSucceeds(updateDoc(doc(ownerDb, 'notes', 'note_tr_priv_ok'), {
      status: 'IN_TRASH',
      deletedAt: 1010,
      deletedByUid: 'ownerA'
    }));
    await assertSucceeds(updateDoc(doc(ownerDb, 'notes', 'note_tr_priv_ok'), {
      status: 'ACTIVE',
      deletedAt: null,
      deletedByUid: ''
    }));

    // 4. Finalized treatment blocks creating/editing notes
    await assertFails(setDoc(doc(ownerDb, 'notes', 'note_tr_fin_fail'), {
      noteId: 'note_tr_fin_fail',
      title: 'No permitido',
      content: 'X',
      contextType: 'TREATMENT',
      treatmentId: 'treat_finished_famA',
      familyId: 'fam_A',
      creatorUid: 'ownerA',
      privacyMode: 'FAMILY_PUBLIC',
      allowedUserIds: [],
      status: 'ACTIVE',
      createdAt: 1006,
      updatedAt: 1006,
      version: 1
    }));

    // 5. Immutable createdAt & immutable revisions subcollection + 30d trash lifecycle
    await assertFails(updateDoc(doc(memberDb, 'notes', 'note_gen_1'), { createdAt: 999 }));
    await assertSucceeds(setDoc(doc(memberDb, 'notes', 'note_gen_1', 'revisions', 'rev_1'), {
      revisionId: 'rev_1',
      noteId: 'note_gen_1',
      versionNumber: 1,
      revisionType: 'CREATED',
      actorUid: 'cuidadorStockA',
      actorName: 'Cuidador Stock',
      timestampMillis: 1000
    }));
    await assertFails(updateDoc(doc(memberDb, 'notes', 'note_gen_1', 'revisions', 'rev_1'), { summary: 'Manipulado' }));
    await assertFails(getDoc(doc(adminDb, 'notes', 'note_gen_1', 'revisions', 'rev_1')));

    // Purge from trash requires status == IN_TRASH first
    await assertFails(deleteDoc(doc(memberDb, 'notes', 'note_gen_1')));
    await assertSucceeds(updateDoc(doc(memberDb, 'notes', 'note_gen_1'), {
      status: 'IN_TRASH',
      deletedAt: 2000,
      deletedByUid: 'cuidadorStockA'
    }));
    await assertSucceeds(deleteDoc(doc(memberDb, 'notes', 'note_gen_1')));

    // Family admin still cannot move or delete another user's PRIVATE_OWNER chat note
    await assertFails(updateDoc(doc(adminDb, 'notes', 'note_chat_priv'), {
      status: 'IN_TRASH',
      deletedAt: 2005,
      deletedByUid: 'adminA'
    }));

    // Cuidador with permissions:null creates, edits, trashes, and restores FAMILY_PUBLIC treatment note
    const nullPermsDb = testEnv.authenticatedContext('cuidadorNullPermsA').firestore();
    await assertSucceeds(setDoc(doc(nullPermsDb, 'notes', 'note_tr_fam_pub'), {
      noteId: 'note_tr_fam_pub',
      title: 'Nota compartida tratamiento',
      content: 'Revisar presión',
      contextType: 'TREATMENT',
      treatmentId: 'treat_A_active',
      familyId: 'fam_A',
      creatorUid: 'cuidadorNullPermsA',
      privacyMode: 'FAMILY_PUBLIC',
      allowedUserIds: [],
      status: 'ACTIVE',
      createdAt: 2010,
      updatedAt: 2010,
      version: 1
    }));
    await assertSucceeds(updateDoc(doc(adminDb, 'notes', 'note_tr_fam_pub'), {
      content: 'Editado por adminA',
      updatedAt: 2011,
      version: 2
    }));
    await assertSucceeds(updateDoc(doc(nullPermsDb, 'notes', 'note_tr_fam_pub'), {
      status: 'IN_TRASH',
      deletedAt: 2012,
      deletedByUid: 'cuidadorNullPermsA'
    }));
    await assertSucceeds(updateDoc(doc(nullPermsDb, 'notes', 'note_tr_fam_pub'), {
      status: 'ACTIVE',
      deletedAt: null,
      deletedByUid: ''
    }));
  });

  it('privatizes and locks shared treatment notes immediately when treatment is unlinked from family', async () => {
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    const adminDb = testEnv.authenticatedContext('adminA').firestore();
    const memberDb = testEnv.authenticatedContext('cuidadorStockA').firestore();

    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'treatments', 'treat_unlink_notes'), {
        treatmentId: 'treat_unlink_notes',
        familyId: 'fam_A',
        userId: 'ownerA',
        ownerId: 'ownerA',
        createdBy: 'ownerA',
        nombre: 'Desvinculable',
        estado: 'En curso',
        notas: 'Texto legado'
      });
    });

    await assertSucceeds(setDoc(doc(ownerDb, 'notes', 'note_unlink_1'), {
      noteId: 'note_unlink_1',
      title: 'Plan compartido',
      content: 'Antes de desvincular',
      contextType: 'TREATMENT',
      treatmentId: 'treat_unlink_notes',
      familyId: 'fam_A',
      creatorUid: 'ownerA',
      privacyMode: 'FAMILY_PUBLIC',
      allowedUserIds: [],
      status: 'ACTIVE',
      createdAt: 3000,
      updatedAt: 3000,
      version: 1
    }));
    await assertSucceeds(getDoc(doc(adminDb, 'notes', 'note_unlink_1')));
    await assertSucceeds(getDoc(doc(memberDb, 'notes', 'note_unlink_1')));

    // Owner unlinks treatment -> sets familyId='' on treatment, then privatizes its notes
    await assertSucceeds(updateDoc(doc(ownerDb, 'treatments', 'treat_unlink_notes'), {
      familyId: '',
      userId: 'ownerA',
      ownerId: 'ownerA',
      createdBy: 'ownerA'
    }));
    await assertSucceeds(updateDoc(doc(ownerDb, 'notes', 'note_unlink_1'), {
      familyId: '',
      familyName: '',
      privacyMode: 'PRIVATE_OWNER',
      allowedUserIds: [],
      updatedAt: 3005,
      lastModifiedByUid: 'ownerA',
      lastModifiedByName: 'Propietario',
      version: 2
    }));

    await assertFails(getDoc(doc(adminDb, 'notes', 'note_unlink_1')));
    await assertFails(getDoc(doc(memberDb, 'notes', 'note_unlink_1')));
    await assertSucceeds(getDoc(doc(ownerDb, 'notes', 'note_unlink_1')));
  });

  it('revokes chat note access immediately when member is removed or chat becomes inactive', async () => {
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    const adminDb = testEnv.authenticatedContext('adminA').firestore();
    const tempMemberDb = testEnv.authenticatedContext('readerA').firestore();

    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'notes', 'note_chat_removed_check'), {
        noteId: 'note_chat_removed_check',
        title: 'Aviso chat',
        content: 'Solo activos en fam_A',
        contextType: 'FAMILY_CHAT',
        treatmentId: '',
        familyId: 'fam_A',
        creatorUid: 'ownerA',
        privacyMode: 'FAMILY_PUBLIC',
        allowedUserIds: [],
        status: 'ACTIVE',
        createdAt: 4000,
        updatedAt: 4000,
        version: 1
      });
    });

    await assertSucceeds(getDoc(doc(tempMemberDb, 'notes', 'note_chat_removed_check')));
    // Privacy change from ownerA to PRIVATE_OWNER excludes adminA immediately
    await assertSucceeds(updateDoc(doc(ownerDb, 'notes', 'note_chat_removed_check'), {
      privacyMode: 'PRIVATE_OWNER',
      allowedUserIds: [],
      updatedAt: 4001,
      version: 2
    }));
    await assertFails(getDoc(doc(adminDb, 'notes', 'note_chat_removed_check')));

    // Restore public visibility then remove readerA membership doc -> readerA immediately denied
    await assertSucceeds(updateDoc(doc(ownerDb, 'notes', 'note_chat_removed_check'), {
      privacyMode: 'FAMILY_PUBLIC',
      allowedUserIds: [],
      updatedAt: 4002,
      version: 3
    }));
    await assertSucceeds(getDoc(doc(tempMemberDb, 'notes', 'note_chat_removed_check')));

    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await deleteDoc(doc(ctx.firestore(), 'families', 'fam_A', 'members', 'readerA'));
    });
    await assertFails(getDoc(doc(tempMemberDb, 'notes', 'note_chat_removed_check')));
  });

  it('supports 30-day trash lifecycle on note_groups and safe therapy archive/restore without physical clinical delete', async () => {
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    const memberDb = testEnv.authenticatedContext('cuidadorStockA').firestore();

    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'therapies', 'therapy_trash_1'), {
        therapyId: 'therapy_trash_1',
        userId: 'ownerA',
        ownerId: 'ownerA',
        createdBy: 'ownerA',
        familyId: 'fam_A',
        nombre: 'Fisioterapia Motora',
        archived: false,
        deletedAt: null,
        deletedBy: '',
        updatedAt: 5000
      });
    });

    // Note group lifecycle: create ACTIVE -> cannot delete while ACTIVE -> move IN_TRASH -> purge
    await assertSucceeds(setDoc(doc(memberDb, 'note_groups', 'grp_priv_1'), {
      groupId: 'grp_priv_1',
      name: 'Seguimiento personal',
      contextType: 'GENERAL',
      treatmentId: '',
      familyId: '',
      creatorUid: 'cuidadorStockA',
      colorKey: 'SKY',
      status: 'ACTIVE',
      createdAt: 5001,
      updatedAt: 5001
    }));
    await assertFails(deleteDoc(doc(memberDb, 'note_groups', 'grp_priv_1')));
    await assertSucceeds(updateDoc(doc(memberDb, 'note_groups', 'grp_priv_1'), {
      status: 'IN_TRASH',
      deletedAt: 5002,
      trashExpiresAt: 5002 + 30 * 24 * 60 * 60 * 1000,
      deletedByUid: 'cuidadorStockA',
      updatedAt: 5002
    }));
    await assertSucceeds(deleteDoc(doc(memberDb, 'note_groups', 'grp_priv_1')));

    // Therapy soft-delete & restore allowed for owner; hard delete remains blocked (clinical history preserved)
    await assertSucceeds(updateDoc(doc(ownerDb, 'therapies', 'therapy_trash_1'), {
      archived: true,
      deletedAt: 5005,
      deletedBy: 'ownerA',
      updatedAt: 5005
    }));
    await assertSucceeds(updateDoc(doc(ownerDb, 'therapies', 'therapy_trash_1'), {
      archived: false,
      deletedAt: null,
      deletedBy: '',
      updatedAt: 5006
    }));
    await assertFails(deleteDoc(doc(ownerDb, 'therapies', 'therapy_trash_1')));
  });

  it('enforces scoped Medications, Treatment Medications, and Schedule queries and blocks suspended readers', async () => {
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    const memberDb = testEnv.authenticatedContext('cuidadorStockA').firestore();
    const suspendedDb = testEnv.authenticatedContext('suspendedA').firestore();
    const outsiderDb = testEnv.authenticatedContext('outsiderB').firestore();

    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'treatments', 'treat_pers_sched'), {
        treatmentId: 'treat_pers_sched',
        familyId: '',
        userId: 'ownerA',
        ownerId: 'ownerA',
        createdBy: 'ownerA',
        nombre: 'Tratamiento personal',
        estado: 'Activo'
      });
      await setDoc(doc(db, 'treatment_medications', 'tm_pers_1'), {
        medicationId: 'tm_pers_1',
        familyId: '',
        treatmentId: 'treat_pers_sched',
        userId: 'ownerA',
        nombre: 'Vitamina D',
        stockActual: 10,
        archived: false
      });
      await setDoc(doc(db, 'medication_schedule', 'sch_pers_tm_1'), {
        scheduleId: 'sch_pers_tm_1',
        medicationId: 'tm_pers_1',
        familyId: '',
        horaProgramada: '09:00',
        ventanaFin: '10:00',
        dosis: 1
      });
    });

    // Personal scoped queries succeed (proves hasMedStockViewPerm short-circuit fix)
    await assertSucceeds(getDocs(query(
      collection(ownerDb, 'treatment_medications'),
      where('treatmentId', '==', 'treat_pers_sched'),
      where('familyId', '==', '')
    )));
    await assertSucceeds(getDocs(query(
      collection(ownerDb, 'medication_schedule'),
      where('medicationId', '==', 'tm_pers_1'),
      where('familyId', '==', '')
    )));

    // Unscoped query without familyId MUST FAIL
    await assertFails(getDocs(query(
      collection(ownerDb, 'treatment_medications'),
      where('treatmentId', '==', 'treat_pers_sched')
    )));

    // Authorized family member reads scoped treatment_medications
    await assertSucceeds(getDocs(query(
      collection(memberDb, 'treatment_medications'),
      where('treatmentId', '==', 'treat_A_active'),
      where('familyId', '==', 'fam_A')
    )));

    // Suspended member & outsider denied family medication/stock reads
    await assertFails(getDoc(doc(suspendedDb, 'medications', 'med_fam_A')));
    await assertFails(getDoc(doc(suspendedDb, 'treatment_medications', 'tm_fam_A_active')));
    await assertFails(getDoc(doc(outsiderDb, 'treatment_medications', 'tm_pers_1')));
  });

  it('enforces scoped Notes/Groups queries, suspended denial, delete-only revision rights, and creator group revocation', async () => {
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    const memberDb = testEnv.authenticatedContext('cuidadorStockA').firestore();
    const suspendedDb = testEnv.authenticatedContext('suspendedA').firestore();
    const outsiderDb = testEnv.authenticatedContext('outsiderB').firestore();

    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'families', 'fam_A', 'members', 'delOnlyAdminA'), {
        uid: 'delOnlyAdminA',
        role: 'admin',
        name: 'Delete Only Admin',
        permissions: { treatView: true, treatEdit: false, treatDelete: true }
      });
      await setDoc(doc(db, 'notes', 'note_gen_scoped'), {
        noteId: 'note_gen_scoped',
        title: 'Nota general',
        content: 'Privada',
        contextType: 'GENERAL',
        treatmentId: '',
        familyId: '',
        creatorUid: 'cuidadorStockA',
        privacyMode: 'PRIVATE_OWNER',
        allowedUserIds: [],
        status: 'ACTIVE',
        createdAt: 1000,
        updatedAt: 1000,
        version: 1
      });
      await setDoc(doc(db, 'note_groups', 'grp_gen_scoped'), {
        groupId: 'grp_gen_scoped',
        name: 'Grupo general',
        contextType: 'GENERAL',
        treatmentId: '',
        familyId: '',
        creatorUid: 'cuidadorStockA',
        colorKey: 'DEFAULT',
        status: 'ACTIVE',
        createdAt: 1000,
        updatedAt: 1000
      });
      await setDoc(doc(db, 'notes', 'note_tr_shared_del'), {
        noteId: 'note_tr_shared_del',
        title: 'Compartida borrable',
        content: 'Texto',
        contextType: 'TREATMENT',
        treatmentId: 'treat_A_active',
        familyId: 'fam_A',
        creatorUid: 'cuidadorStockA',
        privacyMode: 'FAMILY_PUBLIC',
        allowedUserIds: [],
        status: 'ACTIVE',
        createdAt: 1000,
        updatedAt: 1000,
        version: 1
      });
      await setDoc(doc(db, 'notes', 'note_tr_priv_other'), {
        noteId: 'note_tr_priv_other',
        title: 'Privada otro',
        content: 'Secreto',
        contextType: 'TREATMENT',
        treatmentId: 'treat_A_active',
        familyId: 'fam_A',
        creatorUid: 'cuidadorStockA',
        privacyMode: 'PRIVATE_OWNER',
        allowedUserIds: [],
        status: 'ACTIVE',
        createdAt: 1000,
        updatedAt: 1000,
        version: 1
      });
      await setDoc(doc(db, 'note_groups', 'grp_tr_suspended'), {
        groupId: 'grp_tr_suspended',
        name: 'Grupo suspendido',
        contextType: 'TREATMENT',
        treatmentId: 'treat_A_active',
        familyId: 'fam_A',
        creatorUid: 'suspendedA',
        colorKey: 'DEFAULT',
        status: 'ACTIVE',
        createdAt: 1000,
        updatedAt: 1000
      });
    });

    // GENERAL notes/groups succeed ONLY with privacyMode + familyId constraints
    await assertSucceeds(getDocs(query(
      collection(memberDb, 'notes'),
      where('contextType', '==', 'GENERAL'),
      where('creatorUid', '==', 'cuidadorStockA'),
      where('privacyMode', '==', 'PRIVATE_OWNER'),
      where('familyId', '==', '')
    )));
    await assertFails(getDocs(query(
      collection(memberDb, 'notes'),
      where('contextType', '==', 'GENERAL'),
      where('creatorUid', '==', 'cuidadorStockA')
    )));
    await assertSucceeds(getDocs(query(
      collection(memberDb, 'note_groups'),
      where('contextType', '==', 'GENERAL'),
      where('creatorUid', '==', 'cuidadorStockA'),
      where('familyId', '==', '')
    )));

    // Scoped FAMILY TREATMENT note queries succeed for member, denied for suspended & outsider
    await assertSucceeds(getDocs(query(
      collection(memberDb, 'notes'),
      where('contextType', '==', 'TREATMENT'),
      where('treatmentId', '==', 'treat_A_active'),
      where('familyId', '==', 'fam_A'),
      where('privacyMode', '==', 'FAMILY_PUBLIC')
    )));
    await assertFails(getDoc(doc(suspendedDb, 'notes', 'note_tr_shared_del')));
    await assertFails(getDoc(doc(outsiderDb, 'notes', 'note_tr_shared_del')));

    // Suspended creator CANNOT edit/trash family treatment note_group
    await assertFails(updateDoc(doc(suspendedDb, 'note_groups', 'grp_tr_suspended'), {
      name: 'Alterado suspendido',
      updatedAt: 1001
    }));

    // Admin with treatDelete=true, treatEdit=false CAN trash shared note & write MOVED_TO_TRASH revision
    const delAdminDb = testEnv.authenticatedContext('delOnlyAdminA').firestore();
    await assertSucceeds(updateDoc(doc(delAdminDb, 'notes', 'note_tr_shared_del'), {
      status: 'IN_TRASH',
      deletedAt: 2000,
      deletedByUid: 'delOnlyAdminA',
      updatedAt: 2000,
      version: 2
    }));
    await assertSucceeds(setDoc(doc(delAdminDb, 'notes', 'note_tr_shared_del', 'revisions', 'rev_del_admin'), {
      revisionId: 'rev_del_admin',
      noteId: 'note_tr_shared_del',
      versionNumber: 2,
      revisionType: 'MOVED_TO_TRASH',
      actorUid: 'delOnlyAdminA',
      actorName: 'Delete Only Admin',
      timestampMillis: 2000
    }));

    // Treatment owner CANNOT write spoofed revision onto another member's PRIVATE_OWNER note
    await assertFails(setDoc(doc(ownerDb, 'notes', 'note_tr_priv_other', 'revisions', 'rev_spoof'), {
      revisionId: 'rev_spoof',
      noteId: 'note_tr_priv_other',
      versionNumber: 2,
      revisionType: 'CONTENT_EDITED',
      actorUid: 'ownerA',
      actorName: 'Owner A',
      timestampMillis: 2001
    }));
  });

  it('allows full WriteBatch note + initial revision creation with serverTimestamp() for GENERAL, personal TREATMENT, and FAMILY_CHAT and blocks outsiders/non-admins', async () => {
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    const adminDb = testEnv.authenticatedContext('adminA').firestore();
    const memberDb = testEnv.authenticatedContext('cuidadorStockA').firestore();
    const readerDb = testEnv.authenticatedContext('readerA').firestore();
    const outsiderDb = testEnv.authenticatedContext('outsiderB').firestore();

    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'treatments', 'treat_batch_pers'), {
        treatmentId: 'treat_batch_pers',
        familyId: '',
        userId: 'cuidadorStockA',
        ownerId: 'cuidadorStockA',
        createdBy: 'cuidadorStockA',
        nombre: 'Personal Batch',
        estado: 'Activo'
      });
    });

    const buildNotePayload = (noteId, overrides) => ({
      noteId,
      title: 'Nota de prueba',
      content: 'Contenido realista desde MedFamily',
      contextType: 'GENERAL',
      treatmentId: '',
      treatmentName: '',
      familyId: '',
      familyName: '',
      creatorUid: 'cuidadorStockA',
      creatorName: 'Cuidador Stock',
      lastModifiedByUid: 'cuidadorStockA',
      lastModifiedByName: 'Cuidador Stock',
      createdAt: 10000,
      updatedAt: 10000,
      createdAtServer: serverTimestamp(),
      updatedAtServer: serverTimestamp(),
      privacyMode: 'PRIVATE_OWNER',
      allowedUserIds: [],
      colorKey: 'DEFAULT',
      groupId: '',
      previousGroupId: '',
      sortOrder: 0,
      attachedLinks: [],
      status: 'ACTIVE',
      archived: false,
      deletedAt: null,
      deletedByUid: '',
      deletedByName: '',
      deleteScope: 'NONE',
      trashExpiresAt: null,
      reminderEnabled: false,
      reminderAtMillis: null,
      reminderNotificationId: 42,
      version: 1,
      ...overrides
    });

    const buildRevPayload = (noteId, actorUid, overrides = {}) => ({
      revisionId: 'rev_init',
      noteId,
      versionNumber: 1,
      revisionType: 'CREATED',
      actorUid,
      actorName: 'Actor',
      timestampMillis: 10000,
      serverTimestamp: serverTimestamp(),
      previousTitle: '',
      newTitle: 'Nota de prueba',
      previousContent: '',
      newContent: 'Contenido realista desde MedFamily',
      previousColorKey: '',
      newColorKey: 'DEFAULT',
      previousGroupId: '',
      newGroupId: '',
      previousPrivacyMode: '',
      newPrivacyMode: 'PRIVATE_OWNER',
      previousAllowedUserIds: [],
      newAllowedUserIds: [],
      summary: 'Nota creada',
      ...overrides
    });

    // 1. GENERAL (personal) batch create + revision succeeds for author; blocked for admin/owner/outsider
    {
      const b = writeBatch(memberDb);
      b.set(doc(memberDb, 'notes', 'nb_gen'), buildNotePayload('nb_gen', {}));
      b.set(doc(memberDb, 'notes', 'nb_gen', 'revisions', 'rev_init'), buildRevPayload('nb_gen', 'cuidadorStockA'));
      await assertSucceeds(b.commit());
      await assertFails(getDoc(doc(adminDb, 'notes', 'nb_gen')));
      await assertFails(getDoc(doc(outsiderDb, 'notes', 'nb_gen')));
      await assertFails(updateDoc(doc(adminDb, 'notes', 'nb_gen'), { content: 'Hack', updatedAt: 10001 }));
      await assertFails(updateDoc(doc(outsiderDb, 'notes', 'nb_gen'), { content: 'Hack', updatedAt: 10001 }));
    }

    // 2. Personal TREATMENT batch create + revision succeeds for owner; blocked for family admin/outsider
    {
      const b = writeBatch(memberDb);
      b.set(doc(memberDb, 'notes', 'nb_tr_pers'), buildNotePayload('nb_tr_pers', {
        contextType: 'TREATMENT',
        treatmentId: 'treat_batch_pers',
        treatmentName: 'Personal Batch'
      }));
      b.set(doc(memberDb, 'notes', 'nb_tr_pers', 'revisions', 'rev_init'), buildRevPayload('nb_tr_pers', 'cuidadorStockA'));
      await assertSucceeds(b.commit());
      await assertFails(getDoc(doc(adminDb, 'notes', 'nb_tr_pers')));
      await assertFails(getDoc(doc(outsiderDb, 'notes', 'nb_tr_pers')));
    }

    // 3. FAMILY_CHAT public batch create + revision succeeds for member; outsider & readonly cannot create
    {
      const b = writeBatch(memberDb);
      b.set(doc(memberDb, 'notes', 'nb_chat_pub'), buildNotePayload('nb_chat_pub', {
        contextType: 'FAMILY_CHAT',
        familyId: 'fam_A',
        familyName: 'Familia A',
        privacyMode: 'FAMILY_PUBLIC'
      }));
      b.set(doc(memberDb, 'notes', 'nb_chat_pub', 'revisions', 'rev_init'), buildRevPayload('nb_chat_pub', 'cuidadorStockA', {
        newPrivacyMode: 'FAMILY_PUBLIC'
      }));
      await assertSucceeds(b.commit());

      // Scoped query succeeds for fam_A member, fails for outsider
      await assertSucceeds(getDocs(query(
        collection(ownerDb, 'notes'),
        where('contextType', '==', 'FAMILY_CHAT'),
        where('familyId', '==', 'fam_A'),
        where('privacyMode', '==', 'FAMILY_PUBLIC')
      )));
      await assertFails(getDocs(query(
        collection(outsiderDb, 'notes'),
        where('contextType', '==', 'FAMILY_CHAT'),
        where('familyId', '==', 'fam_A'),
        where('privacyMode', '==', 'FAMILY_PUBLIC')
      )));

      // Outsider & readonly cannot create chat note
      const bOut = writeBatch(outsiderDb);
      bOut.set(doc(outsiderDb, 'notes', 'nb_chat_out'), buildNotePayload('nb_chat_out', {
        contextType: 'FAMILY_CHAT',
        familyId: 'fam_A',
        creatorUid: 'outsiderB',
        privacyMode: 'FAMILY_PUBLIC'
      }));
      bOut.set(doc(outsiderDb, 'notes', 'nb_chat_out', 'revisions', 'rev_init'), buildRevPayload('nb_chat_out', 'outsiderB'));
      await assertFails(bOut.commit());

      const bRead = writeBatch(readerDb);
      bRead.set(doc(readerDb, 'notes', 'nb_chat_ro'), buildNotePayload('nb_chat_ro', {
        contextType: 'FAMILY_CHAT',
        familyId: 'fam_A',
        creatorUid: 'readerA',
        privacyMode: 'FAMILY_PUBLIC'
      }));
      bRead.set(doc(readerDb, 'notes', 'nb_chat_ro', 'revisions', 'rev_init'), buildRevPayload('nb_chat_ro', 'readerA'));
      await assertFails(bRead.commit());

      // Admin CAN edit & trash/delete shared chat note; non-author cuidador CANNOT edit/trash another member's chat note
      const bOwnerPub = writeBatch(ownerDb);
      bOwnerPub.set(doc(ownerDb, 'notes', 'nb_chat_owner'), buildNotePayload('nb_chat_owner', {
        contextType: 'FAMILY_CHAT',
        familyId: 'fam_A',
        creatorUid: 'ownerA',
        privacyMode: 'FAMILY_PUBLIC'
      }));
      bOwnerPub.set(doc(ownerDb, 'notes', 'nb_chat_owner', 'revisions', 'rev_init'), buildRevPayload('nb_chat_owner', 'ownerA', {
        newPrivacyMode: 'FAMILY_PUBLIC'
      }));
      await assertSucceeds(bOwnerPub.commit());

      await assertFails(updateDoc(doc(memberDb, 'notes', 'nb_chat_owner'), { content: 'No autorizado', updatedAt: 10002 }));
      await assertFails(updateDoc(doc(memberDb, 'notes', 'nb_chat_owner'), { status: 'IN_TRASH', deletedAt: 10002, deletedByUid: 'cuidadorStockA' }));
      await assertSucceeds(updateDoc(doc(adminDb, 'notes', 'nb_chat_owner'), { content: 'Editado por admin', updatedAt: 10003 }));
      await assertSucceeds(updateDoc(doc(adminDb, 'notes', 'nb_chat_owner'), { status: 'IN_TRASH', deletedAt: 10004, deletedByUid: 'adminA' }));
      await assertSucceeds(deleteDoc(doc(adminDb, 'notes', 'nb_chat_owner')));

      // Non-admin cannot change familyId on note_groups; outsider cannot read/create chat note_groups
      await assertSucceeds(setDoc(doc(ownerDb, 'note_groups', 'grp_chat_owner'), {
        groupId: 'grp_chat_owner',
        name: 'Grupo Chat',
        contextType: 'FAMILY_CHAT',
        treatmentId: '',
        familyId: 'fam_A',
        creatorUid: 'ownerA',
        colorKey: 'DEFAULT',
        status: 'ACTIVE',
        createdAt: 10000,
        updatedAt: 10000
      }));
      await assertFails(getDoc(doc(outsiderDb, 'note_groups', 'grp_chat_owner')));
      await assertFails(updateDoc(doc(memberDb, 'note_groups', 'grp_chat_owner'), { name: 'Intruso', updatedAt: 10001 }));
      await assertFails(updateDoc(doc(ownerDb, 'note_groups', 'grp_chat_owner'), { familyId: 'fam_B', updatedAt: 10001 }));
      await assertSucceeds(updateDoc(doc(adminDb, 'note_groups', 'grp_chat_owner'), { name: 'Renombrado por admin', updatedAt: 10002 }));
    }

    // 4. Shared FAMILY TREATMENT batch create + revision succeeds for cuidador
    {
      const b = writeBatch(memberDb);
      b.set(doc(memberDb, 'notes', 'nb_tr_fam'), buildNotePayload('nb_tr_fam', {
        contextType: 'TREATMENT',
        treatmentId: 'treat_A_active',
        treatmentName: 'Tratamiento A',
        familyId: 'fam_A',
        familyName: 'Familia A',
        privacyMode: 'FAMILY_PUBLIC'
      }));
      b.set(doc(memberDb, 'notes', 'nb_tr_fam', 'revisions', 'rev_init'), buildRevPayload('nb_tr_fam', 'cuidadorStockA', {
        newPrivacyMode: 'FAMILY_PUBLIC'
      }));
      await assertSucceeds(b.commit());
      await assertFails(getDoc(doc(outsiderDb, 'notes', 'nb_tr_fam')));

      // Custom note shared only with ownerA (and a private note owned by cuidadorStockA)
      await testEnv.withSecurityRulesDisabled(async (ctx) => {
        const db = ctx.firestore();
        await setDoc(doc(db, 'notes', 'nb_tr_priv_mem'), buildNotePayload('nb_tr_priv_mem', {
          contextType: 'TREATMENT',
          treatmentId: 'treat_A_active',
          familyId: 'fam_A',
          creatorUid: 'cuidadorStockA',
          privacyMode: 'PRIVATE_OWNER',
          allowedUserIds: []
        }));
        await setDoc(doc(db, 'notes', 'nb_tr_custom_owner'), buildNotePayload('nb_tr_custom_owner', {
          contextType: 'TREATMENT',
          treatmentId: 'treat_A_active',
          familyId: 'fam_A',
          creatorUid: 'cuidadorStockA',
          privacyMode: 'FAMILY_CUSTOM',
          allowedUserIds: ['ownerA']
        }));
        await setDoc(doc(db, 'notes', 'nb_chat_custom_owner'), buildNotePayload('nb_chat_custom_owner', {
          contextType: 'FAMILY_CHAT',
          treatmentId: '',
          familyId: 'fam_A',
          creatorUid: 'cuidadorStockA',
          privacyMode: 'FAMILY_CUSTOM',
          allowedUserIds: ['ownerA']
        }));
      });

      // Verify exact NoteRepository list queries: mine, public, custom (array-contains), groups
      const qMineOwner = query(collection(ownerDb, 'notes'), where('contextType', '==', 'TREATMENT'), where('treatmentId', '==', 'treat_A_active'), where('familyId', '==', 'fam_A'), where('creatorUid', '==', 'ownerA'));
      const qPubOwner = query(collection(ownerDb, 'notes'), where('contextType', '==', 'TREATMENT'), where('treatmentId', '==', 'treat_A_active'), where('familyId', '==', 'fam_A'), where('privacyMode', '==', 'FAMILY_PUBLIC'));
      const qCustOwner = query(collection(ownerDb, 'notes'), where('contextType', '==', 'TREATMENT'), where('treatmentId', '==', 'treat_A_active'), where('familyId', '==', 'fam_A'), where('privacyMode', '==', 'FAMILY_CUSTOM'), where('allowedUserIds', 'array-contains', 'ownerA'));
      const qCustAdmin = query(collection(adminDb, 'notes'), where('contextType', '==', 'TREATMENT'), where('treatmentId', '==', 'treat_A_active'), where('familyId', '==', 'fam_A'), where('privacyMode', '==', 'FAMILY_CUSTOM'), where('allowedUserIds', 'array-contains', 'adminA'));
      const qChatCustOwner = query(collection(ownerDb, 'notes'), where('contextType', '==', 'FAMILY_CHAT'), where('familyId', '==', 'fam_A'), where('privacyMode', '==', 'FAMILY_CUSTOM'), where('allowedUserIds', 'array-contains', 'ownerA'));
      const qTrGroupsOwner = query(collection(ownerDb, 'note_groups'), where('contextType', '==', 'TREATMENT'), where('treatmentId', '==', 'treat_A_active'));
      const qPubOutsider = query(collection(outsiderDb, 'notes'), where('contextType', '==', 'TREATMENT'), where('treatmentId', '==', 'treat_A_active'), where('familyId', '==', 'fam_A'), where('privacyMode', '==', 'FAMILY_PUBLIC'));
      const qCustOutsider = query(collection(outsiderDb, 'notes'), where('contextType', '==', 'TREATMENT'), where('treatmentId', '==', 'treat_A_active'), where('familyId', '==', 'fam_A'), where('privacyMode', '==', 'FAMILY_CUSTOM'), where('allowedUserIds', 'array-contains', 'outsiderB'));

      await assertSucceeds(getDocs(qMineOwner));
      const pubSnap = await assertSucceeds(getDocs(qPubOwner));
      assert.ok(pubSnap.docs.some((d) => d.id === 'nb_tr_fam'));
      const custOwnerSnap = await assertSucceeds(getDocs(qCustOwner));
      assert.deepEqual(custOwnerSnap.docs.map((d) => d.id), ['nb_tr_custom_owner']);
      // 0 matching custom docs for adminA must still succeed (not PERMISSION_DENIED!)
      const custAdminSnap = await assertSucceeds(getDocs(qCustAdmin));
      assert.equal(custAdminSnap.size, 0);
      const chatCustSnap = await assertSucceeds(getDocs(qChatCustOwner));
      assert.deepEqual(chatCustSnap.docs.map((d) => d.id), ['nb_chat_custom_owner']);
      await assertSucceeds(getDocs(qTrGroupsOwner));

      // Privacy & outsider isolation strictly preserved
      await assertFails(getDoc(doc(ownerDb, 'notes', 'nb_tr_priv_mem')));
      await assertFails(getDoc(doc(adminDb, 'notes', 'nb_tr_custom_owner')));
      await assertFails(getDocs(qPubOutsider));
      await assertFails(getDocs(qCustOutsider));
    }
  });

  it('enforces Shopping List strict schema, @Exclude leak protection, multi-family isolation, and legacy cleanup', async () => {
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    const suspendedDb = testEnv.authenticatedContext('suspendedA').firestore();
    const outsiderDb = testEnv.authenticatedContext('outsiderB').firestore();

    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'families', 'fam_A', 'members', 'shopMemberA'), {
        uid: 'shopMemberA',
        role: 'cuidador',
        name: 'Shop Member',
        permissions: {
          shopView: true,
          shopAddItem: true,
          shopEditItem: true,
          shopMarkPurchased: true,
          shopDeleteItem: true
        }
      });
      await setDoc(doc(db, 'shopping_list', 'shop_legacy_leaked'), {
        itemId: 'shop_legacy_leaked',
        userId: 'ownerA',
        familyId: '',
        categoria: 'MEDICAMENTO',
        presentacion: 'Caja x 20',
        linkedMedicationId: '',
        linkedSourceType: '',
        linkedTreatmentId: '',
        medicationTipo: 'pastilla',
        nombre: 'Acetaminofen',
        marcaComercial: '',
        cantidad: 2,
        purchaseUnit: 'caja',
        inventoryUnit: 'tableta',
        unitsPerPurchase: 20,
        quantityToReceiveInventoryUnits: 0,
        precioUnitario: 5.5,
        descripcion: '',
        comprado: false,
        stockConfirmado: false,
        createdAt: 1000,
        updatedAt: 1000,
        pendingInventoryUnits: 40,
        categoryEnum: 'MEDICAMENTO',
        medicationItem: true
      });
    });

    const shopDb = testEnv.authenticatedContext('shopMemberA').firestore();
    const validBase = {
      itemId: 'shop_pers_ok',
      userId: 'ownerA',
      familyId: '',
      categoria: 'MEDICAMENTO',
      presentacion: 'Caja x 10',
      linkedMedicationId: '',
      linkedSourceType: '',
      linkedTreatmentId: '',
      medicationTipo: 'pastilla',
      nombre: 'Ibuprofeno',
      marcaComercial: 'Generico',
      cantidad: 1,
      purchaseUnit: 'caja',
      inventoryUnit: 'tableta',
      unitsPerPurchase: 10,
      quantityToReceiveInventoryUnits: 0,
      precioUnitario: 4.25,
      descripcion: 'Para fiebre',
      comprado: false,
      stockConfirmado: false,
      createdAt: 1000,
      updatedAt: 1000
    };

    // Valid personal create succeeds; leaked computed getters FAIL validShoppingItem
    await assertSucceeds(setDoc(doc(ownerDb, 'shopping_list', 'shop_pers_ok'), validBase));
    await assertFails(setDoc(doc(ownerDb, 'shopping_list', 'shop_leaked_fail'), {
      ...validBase,
      itemId: 'shop_leaked_fail',
      pendingInventoryUnits: 10,
      categoryEnum: 'MEDICAMENTO',
      medicationItem: true
    }));

    // Legacy document update deleting leaked keys succeeds while keeping rules strict
    await assertSucceeds(updateDoc(doc(ownerDb, 'shopping_list', 'shop_legacy_leaked'), {
      comprado: true,
      updatedAt: 2000,
      pendingInventoryUnits: deleteField(),
      categoryEnum: deleteField(),
      medicationItem: deleteField()
    }));

    // Family member CRUD & isolation
    await assertSucceeds(setDoc(doc(shopDb, 'shopping_list', 'shop_fam_ok'), {
      ...validBase,
      itemId: 'shop_fam_ok',
      userId: 'shopMemberA',
      familyId: 'fam_A'
    }));
    await assertSucceeds(getDoc(doc(ownerDb, 'shopping_list', 'shop_fam_ok')));
    await assertSucceeds(updateDoc(doc(ownerDb, 'shopping_list', 'shop_fam_ok'), {
      comprado: true,
      updatedAt: 2001
    }));
    await assertFails(getDoc(doc(outsiderDb, 'shopping_list', 'shop_fam_ok')));
    await assertFails(getDoc(doc(suspendedDb, 'shopping_list', 'shop_fam_ok')));
    await assertFails(getDoc(doc(shopDb, 'shopping_list', 'shop_pers_ok')));
    await assertSucceeds(deleteDoc(doc(shopDb, 'shopping_list', 'shop_fam_ok')));
  });

  it('enforces Family Chat real-time typing indicator privacy, permissions, TTL cap, and removal isolation', async () => {
    const memberDb = testEnv.authenticatedContext('cuidadorStockA').firestore();
    const otherMemberDb = testEnv.authenticatedContext('cuidadorNullPermsA').firestore();
    const readerDb = testEnv.authenticatedContext('readerA').firestore();
    const suspendedDb = testEnv.authenticatedContext('suspendedA').firestore();
    const outsiderDb = testEnv.authenticatedContext('outsiderB').firestore();

    const now = Date.now();

    // Authorized member starts typing with valid TTL lease
    await assertSucceeds(setDoc(doc(memberDb, 'family_chats', 'fam_A', 'presence', 'cuidadorStockA'), {
      uid: 'cuidadorStockA',
      familyId: 'fam_A',
      visibilityMode: 'ALL_FAMILIES',
      awayThresholdMillis: 300000,
      sessions: {},
      isTyping: true,
      typingUpdatedAtMillis: now,
      typingExpiresAtMillis: now + 6500,
      updatedAtMillis: now
    }));

    // Other family member reads typing state; outsider cannot read or write
    await assertSucceeds(getDoc(doc(otherMemberDb, 'family_chats', 'fam_A', 'presence', 'cuidadorStockA')));
    await assertFails(getDoc(doc(outsiderDb, 'family_chats', 'fam_A', 'presence', 'cuidadorStockA')));
    await assertFails(setDoc(doc(outsiderDb, 'family_chats', 'fam_A', 'presence', 'outsiderB'), {
      uid: 'outsiderB',
      familyId: 'fam_A',
      visibilityMode: 'ALL_FAMILIES',
      isTyping: true,
      typingUpdatedAtMillis: now,
      typingExpiresAtMillis: now + 6500,
      updatedAtMillis: now
    }));

    // Spoofing another member's typing doc denied
    await assertFails(updateDoc(doc(otherMemberDb, 'family_chats', 'fam_A', 'presence', 'cuidadorStockA'), {
      isTyping: false,
      typingExpiresAtMillis: 0
    }));

    // Readonly & suspended members CANNOT broadcast isTyping=true
    await assertFails(setDoc(doc(readerDb, 'family_chats', 'fam_A', 'presence', 'readerA'), {
      uid: 'readerA',
      familyId: 'fam_A',
      visibilityMode: 'ALL_FAMILIES',
      isTyping: true,
      typingUpdatedAtMillis: now,
      typingExpiresAtMillis: now + 6500,
      updatedAtMillis: now
    }));
    await assertFails(setDoc(doc(suspendedDb, 'family_chats', 'fam_A', 'presence', 'suspendedA'), {
      uid: 'suspendedA',
      familyId: 'fam_A',
      visibilityMode: 'ALL_FAMILIES',
      isTyping: true,
      typingUpdatedAtMillis: now,
      typingExpiresAtMillis: now + 6500,
      updatedAtMillis: now
    }));

    // HIDDEN visibility CANNOT broadcast isTyping=true
    await assertFails(updateDoc(doc(memberDb, 'family_chats', 'fam_A', 'presence', 'cuidadorStockA'), {
      visibilityMode: 'HIDDEN',
      sessions: {},
      lastDisconnectedAtMillis: 0,
      isTyping: true,
      typingExpiresAtMillis: now + 6500
    }));

    // Excessive TTL (> +30s) rejected to prevent permanently stuck indicators
    await assertFails(updateDoc(doc(memberDb, 'family_chats', 'fam_A', 'presence', 'cuidadorStockA'), {
      isTyping: true,
      typingExpiresAtMillis: now + 120000
    }));

    // Clean stop succeeds; once removed from family, access is revoked immediately
    await assertSucceeds(updateDoc(doc(memberDb, 'family_chats', 'fam_A', 'presence', 'cuidadorStockA'), {
      isTyping: false,
      typingExpiresAtMillis: 0,
      typingUpdatedAtMillis: now + 1000,
      updatedAtMillis: now + 1000
    }));

    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await deleteDoc(doc(ctx.firestore(), 'families', 'fam_A', 'members', 'cuidadorStockA'));
    });
    await assertFails(updateDoc(doc(memberDb, 'family_chats', 'fam_A', 'presence', 'cuidadorStockA'), {
      isTyping: true,
      typingExpiresAtMillis: now + 6500
    }));
    await assertFails(getDoc(doc(memberDb, 'family_chats', 'fam_A', 'presence', 'cuidadorStockA')));
  });

  it('family chat group photo and info updates enforce delegation, HTTPS/preset URLs, and length limits', async () => {
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    const adminDb = testEnv.authenticatedContext('adminA').firestore();
    const memberDb = testEnv.authenticatedContext('cuidadorStockA').firestore();
    const outsiderDb = testEnv.authenticatedContext('outsider').firestore();

    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'family_chats', 'fam_A'), {
        familyId: 'fam_A',
        familyName: 'Familia A',
        groupDescription: 'Desc inicial',
        photoUrl: '',
        allowMemberChangeGroupPhoto: false,
        allowMemberEditGroupInfo: false,
        updatedAt: 100
      });
    });

    // Regular member & outsider denied when delegation flags are false
    await assertFails(updateDoc(doc(memberDb, 'family_chats', 'fam_A'), {
      photoUrl: 'https://example.org/group.png',
      updatedAt: 200
    }));
    await assertFails(updateDoc(doc(memberDb, 'families', 'fam_A'), {
      name: 'Otro nombre',
      description: 'Otra desc',
      updatedAt: 200
    }));
    await assertFails(updateDoc(doc(outsiderDb, 'family_chats', 'fam_A'), {
      photoUrl: 'preset://ic_logo',
      updatedAt: 200
    }));

    // Owner and admin succeed
    await assertSucceeds(updateDoc(doc(ownerDb, 'family_chats', 'fam_A'), {
      photoUrl: 'preset://ic_logo',
      updatedAt: 201
    }));
    await assertSucceeds(updateDoc(doc(adminDb, 'family_chats', 'fam_A'), {
      familyName: 'Familia A Renovada',
      groupDescription: 'Cuidado integral',
      updatedAt: 202
    }));

    // With chat flags enabled, non-admin participants can edit ONLY chat photoUrl and chat groupDescription (NOT familyName, NOT families/*)
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await updateDoc(doc(ctx.firestore(), 'family_chats', 'fam_A'), {
        allowMemberChangeGroupPhoto: true,
        allowMemberEditGroupInfo: true
      });
    });
    await assertSucceeds(updateDoc(doc(memberDb, 'family_chats', 'fam_A'), {
      photoUrl: 'https://example.org/family.jpg',
      updatedAt: 203
    }));
    await assertFails(updateDoc(doc(memberDb, 'family_chats', 'fam_A'), {
      photoUrl: 'http://example.org/insecure.jpg',
      updatedAt: 204
    }));
    await assertFails(updateDoc(doc(memberDb, 'family_chats', 'fam_A'), {
      photoUrl: 'data:image/png;base64,AAAA',
      updatedAt: 204
    }));
    await assertFails(updateDoc(doc(memberDb, 'family_chats', 'fam_A'), {
      photoUrl: 'content://media/external/images/1',
      updatedAt: 204
    }));
    await assertSucceeds(updateDoc(doc(memberDb, 'family_chats', 'fam_A'), {
      groupDescription: 'Descripción solo del chat',
      updatedAt: 205
    }));
    await assertFails(updateDoc(doc(memberDb, 'family_chats', 'fam_A'), {
      familyName: 'Hack',
      groupDescription: 'No permitido cambiar nombre',
      updatedAt: 205
    }));
    await assertFails(updateDoc(doc(memberDb, 'family_chats', 'fam_A'), {
      groupDescription: 'x'.repeat(251),
      updatedAt: 205
    }));
    await assertFails(updateDoc(doc(memberDb, 'families', 'fam_A'), {
      name: 'Familia A Unida',
      description: 'Apoyo diario',
      updatedAt: 206
    }));
    // Verify bidirectional independence: families data stayed untouched after chat photo/description edits!
    const famAfterChatEdit = (await getDoc(doc(adminDb, 'families', 'fam_A'))).data();
    assert.notEqual(famAfterChatEdit.description, 'Descripción solo del chat');
    assert.notEqual(famAfterChatEdit.avatarUrl || '', 'https://example.org/family.jpg');
    // Admin updates ONLY families avatar & description -> chat photo & description stay untouched!
    await assertSucceeds(updateDoc(doc(adminDb, 'families', 'fam_A'), {
      avatarMode: 'IMAGE',
      avatarUrl: 'https://api.dicebear.com/9.x/shapes/png?seed=FamA&size=256',
      description: 'Descripción solo de Familia',
      updatedAt: 206
    }));
    const chatAfterFamEdit = (await getDoc(doc(adminDb, 'family_chats', 'fam_A'))).data();
    assert.equal(chatAfterFamEdit.photoUrl, 'https://example.org/family.jpg');
    assert.equal(chatAfterFamEdit.groupDescription, 'Descripción solo del chat');
    // Admin still must pass strict validation rules on name/description
    await assertFails(updateDoc(doc(adminDb, 'families', 'fam_A'), {
      name: 'AB',
      description: 'Muy corto',
      updatedAt: 207
    }));
    await assertFails(updateDoc(doc(adminDb, 'families', 'fam_A'), {
      name: 'Nombre Valido',
      description: 'x'.repeat(251),
      updatedAt: 208
    }));
  });

  it('FAMILY PROFILE & AVATAR RBAC: only creator/owner or active designated admin can edit identity and avatar', async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'families', 'fam_av'), {
        familyId: 'fam_av',
        name: 'Familia Segura',
        description: 'Descripcion inicial',
        avatarMode: 'INITIALS',
        avatarUrl: '',
        avatarStyle: '',
        avatarSeed: '',
        avatarColorHex: '#1565C0',
        createdBy: 'creatorAv',
        ownerId: 'creatorAv',
        maxMembers: 10,
        activeMemberCount: 5,
        deleted: false
      });
      await setDoc(doc(db, 'families', 'fam_av', 'members', 'creatorAv'), { uid: 'creatorAv', role: 'admin', name: 'Creator' });
      await setDoc(doc(db, 'families', 'fam_av', 'members', 'desigAdmin'), { uid: 'desigAdmin', role: 'admin', name: 'Admin Designado' });
      await setDoc(doc(db, 'families', 'fam_av', 'members', 'suspAdmin'), {
        uid: 'suspAdmin',
        role: 'admin',
        name: 'Admin Suspendido',
        permissionsSuspended: true,
        suspendedUntil: null
      });
      await setDoc(doc(db, 'families', 'fam_av', 'members', 'cgDeleg'), {
        uid: 'cgDeleg',
        role: 'cuidador',
        name: 'Cuidador Con Flags',
        permissions: { familyManageSettings: true, familyManageInvites: true, chatParticipate: true }
      });
      await setDoc(doc(db, 'families', 'fam_av', 'members', 'readerAv'), { uid: 'readerAv', role: 'readonly', name: 'Lector' });
    });

    const creatorDb = testEnv.authenticatedContext('creatorAv').firestore();
    const desigDb = testEnv.authenticatedContext('desigAdmin').firestore();
    const suspDb = testEnv.authenticatedContext('suspAdmin').firestore();
    const cgDelegDb = testEnv.authenticatedContext('cgDeleg').firestore();
    const readerDb = testEnv.authenticatedContext('readerAv').firestore();
    const outsiderDb = testEnv.authenticatedContext('outsiderAv').firestore();

    // Non-admins DENIED (even with familyManageSettings + familyManageInvites!)
    for (const badDb of [suspDb, cgDelegDb, readerDb, outsiderDb]) {
      await assertFails(updateDoc(doc(badDb, 'families', 'fam_av'), {
        name: 'Cambio Ilegal',
        updatedAt: 10
      }));
      await assertFails(updateDoc(doc(badDb, 'families', 'fam_av'), {
        description: 'Hack desc',
        updatedAt: 11
      }));
      await assertFails(updateDoc(doc(badDb, 'families', 'fam_av'), {
        avatarMode: 'IMAGE',
        avatarUrl: 'https://api.dicebear.com/9.x/shapes/png?seed=hack&size=256',
        avatarStyle: 'shapes',
        avatarSeed: 'hack',
        updatedAt: 12
      }));
    }

    // Invite-only delegate CAN still rotate invite fields only
    await assertSucceeds(updateDoc(doc(cgDelegDb, 'families', 'fam_av'), {
      inviteCode: 'ABCD-EFGH-23',
      inviteRevoked: false,
      updatedAt: 15
    }));
    await assertFails(updateDoc(doc(cgDelegDb, 'families', 'fam_av'), {
      inviteCode: 'ABCD-EFGH-24',
      name: 'Sneaky Rename',
      updatedAt: 16
    }));

    // Designated admin CAN edit name, description, and valid DiceBear/Initials avatar
    await assertSucceeds(updateDoc(doc(desigDb, 'families', 'fam_av'), {
      name: 'Familia Segura Pro',
      description: 'Editada por admin designado',
      avatarMode: 'IMAGE',
      avatarUrl: 'https://api.dicebear.com/9.x/shapes/png?seed=Familia%20Segura-1&size=256',
      avatarStyle: 'shapes',
      avatarSeed: 'Familia Segura-1',
      updatedAt: 20
    }));

    // Designated admin CANNOT transfer ownership, change createdBy, or edit creator's member doc
    await assertFails(updateDoc(doc(desigDb, 'families', 'fam_av'), { ownerId: 'desigAdmin' }));
    await assertFails(updateDoc(doc(desigDb, 'families', 'fam_av'), { createdBy: 'desigAdmin' }));
    await assertFails(updateDoc(doc(desigDb, 'families', 'fam_av', 'members', 'creatorAv'), { role: 'readonly' }));

    // Invalid avatar fields DENIED even for creator
    await assertFails(updateDoc(doc(creatorDb, 'families', 'fam_av'), {
      avatarMode: 'IMAGE',
      avatarUrl: 'http://api.dicebear.com/9.x/shapes/png?seed=bad'
    }));
    await assertFails(updateDoc(doc(creatorDb, 'families', 'fam_av'), {
      avatarMode: 'IMAGE',
      avatarUrl: 'javascript:alert(1)'
    }));
    await assertFails(updateDoc(doc(creatorDb, 'families', 'fam_av'), {
      avatarMode: 'INITIALS',
      avatarUrl: 'https://api.dicebear.com/9.x/shapes/png?seed=leftover'
    }));
    await assertFails(updateDoc(doc(creatorDb, 'families', 'fam_av'), {
      avatarColorHex: 'not-a-hex'
    }));

    // Creator switches cleanly back to INITIALS with custom hex color and can revoke designated admin
    await assertSucceeds(updateDoc(doc(creatorDb, 'families', 'fam_av'), {
      avatarMode: 'INITIALS',
      avatarUrl: '',
      avatarStyle: '',
      avatarSeed: '',
      avatarColorHex: '#00897B',
      updatedAt: 30
    }));
    await assertSucceeds(updateDoc(doc(creatorDb, 'families', 'fam_av', 'members', 'desigAdmin'), {
      role: 'readonly'
    }));
    // Revoked admin can no longer edit family info!
    await assertFails(updateDoc(doc(desigDb, 'families', 'fam_av'), {
      name: 'Tras Revocacion',
      updatedAt: 31
    }));
  });

  it('enforces medical_supplies MVP rules: directional perms, atomic getAfter movements, non-negative, concurrency, double-undo block, outsider block, and 24h undo window', async () => {
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    const adminDb = testEnv.authenticatedContext('adminA').firestore();
    const cuidadorDb = testEnv.authenticatedContext('cuidadorStockA').firestore();
    const readerDb = testEnv.authenticatedContext('readerA').firestore();
    const suspendedDb = testEnv.authenticatedContext('suspendedA').firestore();
    const outsiderDb = testEnv.authenticatedContext('outsiderB').firestore();

    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'families', 'fam_A', 'members', 'incOnlyA'), {
        uid: 'incOnlyA',
        role: 'cuidador',
        name: 'Increase Only',
        permissions: { stockView: true, stockViewMovements: true, stockIncrease: true, stockRegisterIn: true, stockDecrease: false, stockRegisterOut: false, stockAdjustQuantities: false }
      });
      await setDoc(doc(db, 'families', 'fam_A', 'members', 'decOnlyA'), {
        uid: 'decOnlyA',
        role: 'cuidador',
        name: 'Decrease Only',
        permissions: { stockView: true, stockViewMovements: true, stockIncrease: false, stockRegisterIn: false, stockDecrease: true, stockRegisterOut: true, stockAdjustQuantities: false }
      });
      await setDoc(doc(db, 'families', 'fam_A', 'members', 'memberNoDelA'), {
        uid: 'memberNoDelA',
        role: 'cuidador',
        name: 'Cuidador B',
        permissions: { stockView: true, stockViewMovements: true, stockDecrease: true, stockIncrease: true, stockAdjustQuantities: false }
      });
    });

    const incOnlyDb = testEnv.authenticatedContext('incOnlyA').firestore();
    const decOnlyDb = testEnv.authenticatedContext('decOnlyA').firestore();
    const memberBDb = testEnv.authenticatedContext('memberNoDelA').firestore();

    const makeSupply = (id, famId, uid, stock, lastMovId = '', overrides = {}) => ({
      supplyId: id,
      familyId: famId,
      userId: uid,
      nombre: 'Alcohol 70 %',
      descripcion: 'Antiséptico tópico',
      category: 'ANTISEPTICO',
      purchaseUnit: 'frasco',
      inventoryUnit: 'ml',
      unitsPerPurchase: 250,
      stockActual: stock,
      stockMinimo: 5,
      quantityPerUse: 5,
      useLabel: 'uso',
      expiryDate: '2028-01-01',
      lotNumber: 'L-1',
      expiryAlertDaysBefore: 30,
      storageLocation: 'Botiquín',
      lastMovementId: lastMovId,
      archived: false,
      createdAt: 1000,
      updatedAt: 1000,
      deletedAt: null,
      deletedBy: '',
      ...overrides
    });

    const makeMov = (movId, famId, uid, supplyId, accion, tipo, qty, before, after, extra = {}) => ({
      movementId: movId,
      familyId: famId,
      treatmentId: '',
      medicationId: '',
      medicationName: 'Alcohol 70 %',
      fecha: '2026-12-23',
      hora: '15:00',
      accion,
      cantidadModificada: qty,
      usuarioResponsable: uid,
      estadoAnterior: `${before} ml`,
      estadoNuevo: `${after} ml`,
      logId: '',
      userId: uid,
      tipoMovimiento: tipo,
      observaciones: '',
      timestampMillis: Date.now(),
      itemType: 'SUPPLY',
      supplyId,
      unit: 'ml',
      stockBefore: before,
      stockAfter: after,
      undone: false,
      undoneAt: 0,
      undoneByUid: '',
      undoneByName: '',
      revertsMovementId: '',
      createdAtServer: serverTimestamp(),
      ...extra
    });

    const useTx = (db, uid, famId, supplyId, movId, qty, overrideAfter = null, overrideMovQty = null) =>
      runTransaction(db, async (tx) => {
        const sRef = doc(db, 'medical_supplies', supplyId);
        const sSnap = await tx.get(sRef);
        const before = sSnap.data().stockActual;
        const after = overrideAfter !== null ? overrideAfter : before - qty;
        const movQty = overrideMovQty !== null ? overrideMovQty : qty;
        tx.update(sRef, { stockActual: after, lastMovementId: movId, updatedAt: Date.now() });
        tx.set(doc(db, 'stock_movements', movId), makeMov(movId, famId, uid, supplyId, 'uso_insumo', 'SALIDA', movQty, before, after));
      });

    const restockTx = (db, uid, famId, supplyId, movId, qty) =>
      runTransaction(db, async (tx) => {
        const sRef = doc(db, 'medical_supplies', supplyId);
        const sSnap = await tx.get(sRef);
        const before = sSnap.data().stockActual;
        const after = before + qty;
        tx.update(sRef, { stockActual: after, lastMovementId: movId, updatedAt: Date.now() });
        tx.set(doc(db, 'stock_movements', movId), makeMov(movId, famId, uid, supplyId, 'reposicion_insumo', 'ENTRADA', qty, before, after));
      });

    const undoTx = (db, uid, origId, overrideRestoreQty = null, overrideTargetStock = null, bypassClientGuard = false) =>
      runTransaction(db, async (tx) => {
        const origRef = doc(db, 'stock_movements', origId);
        const undoId = 'undo_' + origId;
        const undoRef = doc(db, 'stock_movements', undoId);
        const origSnap = await tx.get(origRef);
        const orig = origSnap.data();
        const uSnap = await tx.get(undoRef);
        if (!bypassClientGuard && (orig.undone || uSnap.exists())) throw new Error('already undone');
        const sRef = doc(db, 'medical_supplies', orig.supplyId);
        const sSnap = await tx.get(sRef);
        const before = sSnap.data().stockActual;
        const qty = overrideRestoreQty !== null ? overrideRestoreQty : orig.cantidadModificada;
        const after = overrideTargetStock !== null ? overrideTargetStock : before + qty;
        tx.update(sRef, { stockActual: after, lastMovementId: undoId, updatedAt: Date.now() });
        tx.update(origRef, { undone: true, undoneAt: Date.now(), undoneByUid: uid, undoneByName: uid });
        tx.set(undoRef, makeMov(undoId, orig.familyId, uid, orig.supplyId, 'reversion_uso', 'ENTRADA', qty, before, after, { revertsMovementId: origId }));
      });

    // 1. Personal supply: create atomically with initial movement; admin & outsider blocked
    {
      const b = writeBatch(cuidadorDb);
      b.set(doc(cuidadorDb, 'medical_supplies', 'sup_pers_1'), makeSupply('sup_pers_1', '', 'cuidadorStockA', 50, 'mov_pers_init'));
      b.set(doc(cuidadorDb, 'stock_movements', 'mov_pers_init'), makeMov('mov_pers_init', '', 'cuidadorStockA', 'sup_pers_1', 'alta_insumo', 'ENTRADA', 50, 0, 50));
      await assertSucceeds(b.commit());
      await assertFails(getDoc(doc(adminDb, 'medical_supplies', 'sup_pers_1')));
      await assertFails(getDoc(doc(outsiderDb, 'medical_supplies', 'sup_pers_1')));
      await assertFails(useTx(adminDb, 'adminA', '', 'sup_pers_1', 'mov_pers_bad', 5));
    }

    // 2. Family supply: cannot create with stock > 0 WITHOUT initial movement; valid atomic create succeeds
    {
      await assertFails(setDoc(doc(ownerDb, 'medical_supplies', 'sup_fam_nomov'), makeSupply('sup_fam_nomov', 'fam_A', 'ownerA', 20, '')));
      const b = writeBatch(ownerDb);
      b.set(doc(ownerDb, 'medical_supplies', 'sup_fam_1'), makeSupply('sup_fam_1', 'fam_A', 'ownerA', 20, 'mov_fam_init'));
      b.set(doc(ownerDb, 'stock_movements', 'mov_fam_init'), makeMov('mov_fam_init', 'fam_A', 'ownerA', 'sup_fam_1', 'alta_insumo', 'ENTRADA', 20, 0, 20));
      await assertSucceeds(b.commit());
    }

    // 3. Outsider, readOnly, suspended blocked from reading/using/restocking
    await assertFails(getDoc(doc(outsiderDb, 'medical_supplies', 'sup_fam_1')));
    await assertFails(useTx(outsiderDb, 'outsiderB', 'fam_A', 'sup_fam_1', 'mov_out', 1));
    await assertFails(useTx(readerDb, 'readerA', 'fam_A', 'sup_fam_1', 'mov_ro', 1));
    await assertFails(restockTx(readerDb, 'readerA', 'fam_A', 'sup_fam_1', 'mov_ro_inc', 5));
    await assertFails(useTx(suspendedDb, 'suspendedA', 'fam_A', 'sup_fam_1', 'mov_susp', 1));

    // 4. Directional permissions: increaseOnly cannot decrease; decreaseOnly cannot increase (except valid undo!)
    await assertFails(useTx(incOnlyDb, 'incOnlyA', 'fam_A', 'sup_fam_1', 'mov_inc_try_dec', 2));
    await assertSucceeds(restockTx(incOnlyDb, 'incOnlyA', 'fam_A', 'sup_fam_1', 'mov_inc_ok', 5)); // 20 -> 25
    await assertFails(restockTx(decOnlyDb, 'decOnlyA', 'fam_A', 'sup_fam_1', 'mov_dec_try_inc', 5));
    await assertSucceeds(useTx(decOnlyDb, 'decOnlyA', 'fam_A', 'sup_fam_1', 'mov_dec_ok', 5)); // 25 -> 20
    // Valid undo by decreaseOnly IS allowed even though it increases stockActual!
    await assertSucceeds(undoTx(decOnlyDb, 'decOnlyA', 'mov_dec_ok')); // 20 -> 25

    // 5. Direct stockActual update without movement, metadata+stock sneak, mismatched qty, forged standalone movement -> ALL REJECTED
    await assertFails(updateDoc(doc(ownerDb, 'medical_supplies', 'sup_fam_1'), { stockActual: 99, updatedAt: Date.now() }));
    await assertFails(updateDoc(doc(ownerDb, 'medical_supplies', 'sup_fam_1'), { nombre: 'Sneak', stockActual: 10, lastMovementId: 'mov_sneak', updatedAt: Date.now() }));
    await assertFails(useTx(ownerDb, 'ownerA', 'fam_A', 'sup_fam_1', 'mov_mismatch', 3, null, 1));
    await assertFails(setDoc(doc(ownerDb, 'stock_movements', 'mov_forged'), makeMov('mov_forged', 'fam_A', 'ownerA', 'sup_fam_1', 'uso_insumo', 'SALIDA', 1, 25, 24)));
    await assertFails(useTx(ownerDb, 'ownerA', 'fam_A', 'sup_fam_1', 'mov_dec_ok', 1)); // replay existing movement ID

    // 6. Correction #3 & #4: Undo sums original qty to CURRENT stock (NOT estadoAnterior); no double undo; no wrong qty; non-admin blocked
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await updateDoc(doc(ctx.firestore(), 'medical_supplies', 'sup_fam_1'), { stockActual: 20 });
    });
    await assertSucceeds(useTx(cuidadorDb, 'cuidadorStockA', 'fam_A', 'sup_fam_1', 'mov_u1', 3)); // 20 -> 17
    await assertSucceeds(useTx(memberBDb, 'memberNoDelA', 'fam_A', 'sup_fam_1', 'mov_u2', 5)); // 17 -> 12
    // Non-admin member B cannot undo cuidadorStockA's movement
    await assertFails(undoTx(memberBDb, 'memberNoDelA', 'mov_u1'));
    // Trying to restore estadoAnterior (20) instead of current+3 (15) -> REJECTED
    await assertFails(undoTx(cuidadorDb, 'cuidadorStockA', 'mov_u1', 3, 20));
    // Trying to restore wrong qty (4 instead of 3) -> REJECTED
    await assertFails(undoTx(cuidadorDb, 'cuidadorStockA', 'mov_u1', 4, 16));
    // Valid undo: 12 + 3 = 15 (NOT 20!)
    await assertSucceeds(undoTx(cuidadorDb, 'cuidadorStockA', 'mov_u1'));
    assert.equal((await getDoc(doc(ownerDb, 'medical_supplies', 'sup_fam_1'))).data().stockActual, 15);
    // Double undo sequential -> REJECTED both by client guard AND by Firestore Rules server-side
    await assert.rejects(() => undoTx(cuidadorDb, 'cuidadorStockA', 'mov_u1'), /already undone/);
    await assertFails(undoTx(cuidadorDb, 'cuidadorStockA', 'mov_u1', null, null, true));
    await assertFails(undoTx(adminDb, 'adminA', 'mov_u1', null, null, true));
    // Admin CAN undo memberB's movement within 24h -> 15 + 5 = 20
    await assertSucceeds(undoTx(adminDb, 'adminA', 'mov_u2'));
    assert.equal((await getDoc(doc(ownerDb, 'medical_supplies', 'sup_fam_1'))).data().stockActual, 20);

    // 7. Undo at exact 24h boundary (>= 86400000 ms) or after 24h -> REJECTED; tampering createdAtServer/timestampMillis -> REJECTED
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      const exactTs = Date.now() - 24 * 60 * 60 * 1000;
      const oldTs = Date.now() - 25 * 60 * 60 * 1000;
      await setDoc(doc(db, 'stock_movements', 'mov_exact_24h'), makeMov('mov_exact_24h', 'fam_A', 'cuidadorStockA', 'sup_fam_1', 'uso_insumo', 'SALIDA', 2, 22, 20, {
        timestampMillis: exactTs,
        createdAtServer: Timestamp.fromMillis(exactTs)
      }));
      await setDoc(doc(db, 'stock_movements', 'mov_old_25h'), makeMov('mov_old_25h', 'fam_A', 'cuidadorStockA', 'sup_fam_1', 'uso_insumo', 'SALIDA', 2, 22, 20, {
        timestampMillis: oldTs,
        createdAtServer: Timestamp.fromMillis(oldTs)
      }));
    });
    await assertFails(undoTx(cuidadorDb, 'cuidadorStockA', 'mov_exact_24h'));
    await assertFails(undoTx(cuidadorDb, 'cuidadorStockA', 'mov_old_25h'));
    await assertFails(updateDoc(doc(cuidadorDb, 'stock_movements', 'mov_old_25h'), {
      timestampMillis: Date.now(),
      createdAtServer: Timestamp.fromMillis(Date.now())
    }));

    // 8. Insufficient stock / never negative
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), 'medical_supplies', 'sup_low'), makeSupply('sup_low', 'fam_A', 'ownerA', 5, ''));
    });
    await assertFails(useTx(cuidadorDb, 'cuidadorStockA', 'fam_A', 'sup_low', 'mov_neg', 6)); // stockAfter = -1

    // 9. Concurrency: two simultaneous uses on stock=10 (each -3).
    // Note: in the local Firestore Emulator, checkCommit evaluates rules against the newly committed
    // stock (7) before returning ABORTED, so the losing stale tx may fail with PERMISSION_DENIED instead
    // of auto-retrying; either way NO lost update may occur, and retrying the losing tx lands at 4.
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), 'medical_supplies', 'sup_conc_ok'), makeSupply('sup_conc_ok', 'fam_A', 'ownerA', 10, ''));
    });
    const s9Ops = [
      () => useTx(cuidadorDb, 'cuidadorStockA', 'fam_A', 'sup_conc_ok', 'mov_conc_1', 3),
      () => useTx(memberBDb, 'memberNoDelA', 'fam_A', 'sup_conc_ok', 'mov_conc_2', 3)
    ];
    const s9Res = await Promise.allSettled(s9Ops.map((fn) => fn()));
    const s9Fulfilled = s9Res.filter((r) => r.status === 'fulfilled').length;
    assert.ok(s9Fulfilled >= 1, 'at least one concurrent tx must succeed');
    if (s9Fulfilled === 1) {
      assert.equal((await getDoc(doc(ownerDb, 'medical_supplies', 'sup_conc_ok'))).data().stockActual, 7);
      const retryIdx = s9Res.findIndex((r) => r.status === 'rejected');
      await assertSucceeds(s9Ops[retryIdx]());
    }
    assert.equal((await getDoc(doc(ownerDb, 'medical_supplies', 'sup_conc_ok'))).data().stockActual, 4);

    // 10. Concurrency with tight stock=5 (two simultaneous uses of 4) -> EXACTLY 1 succeeds, 1 fails, stock=1!
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), 'medical_supplies', 'sup_conc_tight'), makeSupply('sup_conc_tight', 'fam_A', 'ownerA', 5, ''));
    });
    const tightResults = await Promise.allSettled([
      useTx(cuidadorDb, 'cuidadorStockA', 'fam_A', 'sup_conc_tight', 'mov_tight_1', 4),
      useTx(memberBDb, 'memberNoDelA', 'fam_A', 'sup_conc_tight', 'mov_tight_2', 4)
    ]);
    assert.equal(tightResults.filter((r) => r.status === 'fulfilled').length, 1);
    assert.equal(tightResults.filter((r) => r.status === 'rejected').length, 1);
    assert.equal((await getDoc(doc(ownerDb, 'medical_supplies', 'sup_conc_tight'))).data().stockActual, 1);

    // 11. Concurrent double undo on same movement -> EXACTLY 1 succeeds, stock restored once!
    const winMovId = tightResults[0].status === 'fulfilled' ? 'mov_tight_1' : 'mov_tight_2';
    const undoRace = await Promise.allSettled([
      undoTx(adminDb, 'adminA', winMovId),
      undoTx(ownerDb, 'ownerA', winMovId)
    ]);
    assert.equal(undoRace.filter((r) => r.status === 'fulfilled').length, 1);
    assert.equal(undoRace.filter((r) => r.status === 'rejected').length, 1);
    assert.equal((await getDoc(doc(ownerDb, 'medical_supplies', 'sup_conc_tight'))).data().stockActual, 5);
  });

  it('enforces supUndoMemOk stock permission after demotion, stock_movements update immutability across all branches, and documents family/account lifecycle behavior', async () => {
    const adminDb = testEnv.authenticatedContext('adminA').firestore();
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    const cuidadorDb = testEnv.authenticatedContext('cuidadorStockA').firestore();
    const demotedDb = testEnv.authenticatedContext('demotedUndoA').firestore();
    const noStockPermDb = testEnv.authenticatedContext('noStockPermA').firestore();

    const makeSupply = (id, famId, uid, stock, lastMovId = '') => ({
      supplyId: id,
      familyId: famId,
      userId: uid,
      nombre: 'Gasas estériles',
      descripcion: 'Curación',
      category: 'CURACION',
      purchaseUnit: 'paquete',
      inventoryUnit: 'unidad',
      unitsPerPurchase: 10,
      stockActual: stock,
      stockMinimo: 2,
      quantityPerUse: 1,
      useLabel: 'uso',
      expiryDate: '2028-01-01',
      lotNumber: 'L-2',
      expiryAlertDaysBefore: 30,
      storageLocation: 'Botiquín',
      lastMovementId: lastMovId,
      archived: false,
      createdAt: 1000,
      updatedAt: 1000,
      deletedAt: null,
      deletedBy: ''
    });

    const makeMov = (movId, famId, uid, supplyId, accion, tipo, qty, before, after, extra = {}) => ({
      movementId: movId,
      familyId: famId,
      treatmentId: '',
      medicationId: '',
      medicationName: 'Gasas estériles',
      fecha: '2026-12-23',
      hora: '15:30',
      accion,
      cantidadModificada: qty,
      usuarioResponsable: uid,
      estadoAnterior: `${before} unidad`,
      estadoNuevo: `${after} unidad`,
      logId: '',
      userId: uid,
      tipoMovimiento: tipo,
      observaciones: '',
      timestampMillis: Date.now(),
      itemType: 'SUPPLY',
      supplyId,
      unit: 'unidad',
      stockBefore: before,
      stockAfter: after,
      undone: false,
      undoneAt: 0,
      undoneByUid: '',
      undoneByName: '',
      revertsMovementId: '',
      createdAtServer: serverTimestamp(),
      ...extra
    });

    const useTx = (db, uid, famId, supplyId, movId, qty) =>
      runTransaction(db, async (tx) => {
        const sRef = doc(db, 'medical_supplies', supplyId);
        const sSnap = await tx.get(sRef);
        const before = sSnap.data().stockActual;
        const after = before - qty;
        tx.update(sRef, { stockActual: after, lastMovementId: movId, updatedAt: Date.now() });
        tx.set(doc(db, 'stock_movements', movId), makeMov(movId, famId, uid, supplyId, 'uso_insumo', 'SALIDA', qty, before, after));
      });

    const undoTx = (db, uid, origId, extraOrigFields = {}) =>
      runTransaction(db, async (tx) => {
        const origRef = doc(db, 'stock_movements', origId);
        const undoId = 'undo_' + origId;
        const undoRef = doc(db, 'stock_movements', undoId);
        const orig = (await tx.get(origRef)).data();
        const sRef = doc(db, 'medical_supplies', orig.supplyId);
        const before = (await tx.get(sRef)).data().stockActual;
        const qty = orig.cantidadModificada;
        const after = before + qty;
        tx.update(sRef, { stockActual: after, lastMovementId: undoId, updatedAt: Date.now() });
        tx.update(origRef, { undone: true, undoneAt: Date.now(), undoneByUid: uid, undoneByName: uid, ...extraOrigFields });
        tx.set(undoRef, makeMov(undoId, orig.familyId, uid, orig.supplyId, 'reversion_uso', 'ENTRADA', qty, before, after, { revertsMovementId: origId }));
      });

    // === 1. supUndoMemOk: author demoted to readonly (with or without explicit permissions map) or cuidador without INC/DEC cannot undo ===
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'families', 'fam_A', 'members', 'demotedUndoA'), {
        uid: 'demotedUndoA',
        role: 'cuidador',
        name: 'Demoted User'
      });
      await setDoc(doc(db, 'families', 'fam_A', 'members', 'noStockPermA'), {
        uid: 'noStockPermA',
        role: 'cuidador',
        name: 'No Stock Perm',
        permissions: { stockView: true, stockViewMovements: true, stockDecrease: true, stockIncrease: false, stockRegisterIn: false, stockRegisterOut: false, stockAdjustQuantities: false }
      });
      await setDoc(doc(db, 'medical_supplies', 'sup_demote'), makeSupply('sup_demote', 'fam_A', 'ownerA', 20));
    });

    await assertSucceeds(useTx(demotedDb, 'demotedUndoA', 'fam_A', 'sup_demote', 'mov_demote_use', 3)); // 20 -> 17
    await assertSucceeds(useTx(noStockPermDb, 'noStockPermA', 'fam_A', 'sup_demote', 'mov_noperm_use', 2)); // 17 -> 15

    // Pass author to readonly (without permissions map) -> undo MUST FAIL
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await updateDoc(doc(ctx.firestore(), 'families', 'fam_A', 'members', 'demotedUndoA'), {
        role: 'readonly'
      });
    });
    await assertFails(undoTx(demotedDb, 'demotedUndoA', 'mov_demote_use'));

    // Pass author to readonly (with explicit false perms map) -> undo MUST FAIL
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await updateDoc(doc(ctx.firestore(), 'families', 'fam_A', 'members', 'demotedUndoA'), {
        role: 'readonly',
        permissions: { stockView: true, stockViewMovements: true, stockDecrease: false, stockIncrease: false, stockRegisterIn: false, stockRegisterOut: false, stockAdjustQuantities: false }
      });
    });
    await assertFails(undoTx(demotedDb, 'demotedUndoA', 'mov_demote_use'));

    // Cuidador who later loses both decrease and increase stock permissions -> undo MUST FAIL
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await updateDoc(doc(ctx.firestore(), 'families', 'fam_A', 'members', 'noStockPermA'), {
        permissions: { stockView: true, stockViewMovements: true, stockDecrease: false, stockIncrease: false, stockRegisterIn: false, stockRegisterOut: false, stockAdjustQuantities: false }
      });
    });
    await assertFails(undoTx(noStockPermDb, 'noStockPermA', 'mov_noperm_use'));
    assert.equal((await getDoc(doc(ownerDb, 'medical_supplies', 'sup_demote'))).data().stockActual, 15);
    assert.equal((await getDoc(doc(ownerDb, 'stock_movements', 'mov_demote_use'))).data().undone, false);

    // Admin can still undo demoted user's movement (15 -> 18)
    await assertSucceeds(undoTx(adminDb, 'adminA', 'mov_demote_use'));
    assert.equal((await getDoc(doc(ownerDb, 'medical_supplies', 'sup_demote'))).data().stockActual, 18);

    // === 2. stock_movements update immutability across undo + ALL 3 legacy cleanup branches ===
    // 2a. supMovementUndoMarkOk cannot mutate supplyId, itemType, cantidadModificada, stockBefore, stockAfter or flip undone back/standalone
    await assertFails(updateDoc(doc(adminDb, 'stock_movements', 'mov_noperm_use'), { undone: true }));
    await assertFails(undoTx(adminDb, 'adminA', 'mov_noperm_use', { supplyId: 'sup_other' }));
    await assertFails(undoTx(adminDb, 'adminA', 'mov_noperm_use', { itemType: 'MEDICATION' }));
    await assertFails(undoTx(adminDb, 'adminA', 'mov_noperm_use', { cantidadModificada: 99 }));
    await assertFails(undoTx(adminDb, 'adminA', 'mov_noperm_use', { stockBefore: 99 }));
    await assertFails(undoTx(adminDb, 'adminA', 'mov_noperm_use', { stockAfter: 99 }));
    await assertFails(updateDoc(doc(adminDb, 'stock_movements', 'mov_demote_use'), { undone: false }));

    // 2b. familyDeletionCleanup: only familyId may change
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'families', 'fam_del_imm'), { familyId: 'fam_del_imm', name: 'Fam Del Imm', createdBy: 'ownerDelImm', ownerId: 'ownerDelImm', deleted: true });
      await setDoc(doc(db, 'stock_movements', 'mov_del_imm'), makeMov('mov_del_imm', 'fam_del_imm', 'ownerDelImm', 'sup_del_imm', 'uso_insumo', 'SALIDA', 2, 10, 8));
    });
    const ownerDelImmDb = testEnv.authenticatedContext('ownerDelImm').firestore();
    for (const badPatch of [
      { familyId: '', undone: true },
      { familyId: '', supplyId: 'hacked' },
      { familyId: '', itemType: 'MEDICATION' },
      { familyId: '', cantidadModificada: 99 },
      { familyId: '', stockBefore: 99 },
      { familyId: '', stockAfter: 99 },
      { undone: true }
    ]) {
      await assertFails(updateDoc(doc(ownerDelImmDb, 'stock_movements', 'mov_del_imm'), badPatch));
    }
    await assertSucceeds(updateDoc(doc(ownerDelImmDb, 'stock_movements', 'mov_del_imm'), { familyId: '' }));

    // 2c. treatmentUnlinkCleanup & privateTreatmentRecordsCleanup: only familyId may change
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'treatments', 'treat_imm_unlink'), {
        treatmentId: 'treat_imm_unlink',
        familyId: '',
        userId: 'ownerA',
        ownerId: 'ownerA',
        createdBy: 'ownerA',
        nombre: 'Unlinked'
      });
      await setDoc(doc(db, 'stock_movements', 'mov_unlink_imm'), {
        movementId: 'mov_unlink_imm',
        familyId: 'fam_A',
        treatmentId: 'treat_imm_unlink',
        medicationId: 'med_x',
        itemType: 'MEDICATION',
        supplyId: '',
        tipoMovimiento: 'SALIDA',
        accion: 'consumo',
        cantidadModificada: 2,
        stockBefore: 10,
        stockAfter: 8,
        undone: false,
        userId: 'ownerA'
      });
    });
    for (const badPatch of [
      { familyId: '', undone: true },
      { familyId: '', supplyId: 'hacked' },
      { familyId: '', itemType: 'SUPPLY' },
      { familyId: '', cantidadModificada: 99 },
      { familyId: '', stockBefore: 50 },
      { familyId: '', stockAfter: 48 }
    ]) {
      await assertFails(updateDoc(doc(ownerDb, 'stock_movements', 'mov_unlink_imm'), badPatch));
      await assertFails(updateDoc(doc(cuidadorDb, 'stock_movements', 'mov_unlink_imm'), badPatch));
    }
    await assertSucceeds(updateDoc(doc(ownerDb, 'stock_movements', 'mov_unlink_imm'), { familyId: '' }));
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await updateDoc(doc(ctx.firestore(), 'stock_movements', 'mov_unlink_imm'), { familyId: 'fam_A' });
    });
    await assertSucceeds(updateDoc(doc(cuidadorDb, 'stock_movements', 'mov_unlink_imm'), { familyId: '' }));

    // === 4. Lifecycle enforcement (history preserved, no deletes) ===
    // 4a. Non-owner leaving family loses access to family supply & history; personal supply remains intact; remaining admin keeps access & can undo
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'families', 'fam_lc_leave'), { familyId: 'fam_lc_leave', name: 'Fam Leave', createdBy: 'stayAdmin', ownerId: 'stayAdmin', deleted: false });
      await setDoc(doc(db, 'families', 'fam_lc_leave', 'members', 'stayAdmin'), { uid: 'stayAdmin', role: 'admin', name: 'Stay Admin' });
      await setDoc(doc(db, 'families', 'fam_lc_leave', 'members', 'leaverU'), { uid: 'leaverU', role: 'cuidador', name: 'Leaver' });
      await setDoc(doc(db, 'medical_supplies', 'sup_lc_fam'), makeSupply('sup_lc_fam', 'fam_lc_leave', 'leaverU', 10));
      await setDoc(doc(db, 'medical_supplies', 'sup_lc_pers'), makeSupply('sup_lc_pers', '', 'leaverU', 5));
    });
    const leaverDb = testEnv.authenticatedContext('leaverU').firestore();
    const stayAdminDb = testEnv.authenticatedContext('stayAdmin').firestore();
    await assertSucceeds(useTx(leaverDb, 'leaverU', 'fam_lc_leave', 'sup_lc_fam', 'mov_lc_leave_use', 2)); // 10 -> 8
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await deleteDoc(doc(ctx.firestore(), 'families', 'fam_lc_leave', 'members', 'leaverU'));
    });
    await assertSucceeds(getDoc(doc(leaverDb, 'medical_supplies', 'sup_lc_pers')));
    await assertFails(getDoc(doc(leaverDb, 'medical_supplies', 'sup_lc_fam')));
    await assertFails(useTx(leaverDb, 'leaverU', 'fam_lc_leave', 'sup_lc_fam', 'mov_lc_after_leave', 1));
    await assertFails(undoTx(leaverDb, 'leaverU', 'mov_lc_leave_use'));
    await assertSucceeds(getDoc(doc(stayAdminDb, 'medical_supplies', 'sup_lc_fam')));
    await assertSucceeds(getDoc(doc(stayAdminDb, 'stock_movements', 'mov_lc_leave_use')));
    await assertSucceeds(undoTx(stayAdminDb, 'stayAdmin', 'mov_lc_leave_use')); // 8 -> 10

    // 4b. Fixed: former createdBy who transferred ownerId & left WITHOUT member doc is DENIED on ALL stock_movements (get & list, SUPPLY & MEDICATION); newOwner keeps access; legacy family without ownerId falls back to createdBy
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'families', 'fam_lc_xfer'), { familyId: 'fam_lc_xfer', name: 'Fam Xfer', createdBy: 'formerCreator', ownerId: 'newOwner', deleted: false });
      await setDoc(doc(db, 'families', 'fam_lc_xfer', 'members', 'newOwner'), { uid: 'newOwner', role: 'admin', name: 'New Owner' });
      await setDoc(doc(db, 'families', 'fam_lc_xfer', 'members', 'activeStaffXfer'), { uid: 'activeStaffXfer', role: 'cuidador', name: 'Active Staff' });
      await setDoc(doc(db, 'medical_supplies', 'sup_lc_xfer'), makeSupply('sup_lc_xfer', 'fam_lc_xfer', 'newOwner', 12));
      await setDoc(doc(db, 'stock_movements', 'mov_lc_xfer'), makeMov('mov_lc_xfer', 'fam_lc_xfer', 'formerCreator', 'sup_lc_xfer', 'uso_insumo', 'SALIDA', 1, 13, 12));
      await setDoc(doc(db, 'stock_movements', 'mov_lc_xfer_med'), {
        movementId: 'mov_lc_xfer_med', familyId: 'fam_lc_xfer', treatmentId: '', medicationId: 'm_x',
        itemType: 'MEDICATION', accion: 'ajuste_manual', cantidadModificada: 2, userId: 'newOwner'
      });
      await setDoc(doc(db, 'families', 'fam_lc_legacy'), { familyId: 'fam_lc_legacy', name: 'Fam Legacy', createdBy: 'legacyCreator', deleted: false });
      await setDoc(doc(db, 'medical_supplies', 'sup_lc_legacy'), makeSupply('sup_lc_legacy', 'fam_lc_legacy', 'legacyCreator', 6));
      await setDoc(doc(db, 'stock_movements', 'mov_lc_legacy'), makeMov('mov_lc_legacy', 'fam_lc_legacy', 'legacyCreator', 'sup_lc_legacy', 'alta_insumo', 'ENTRADA', 6, 0, 6));
    });
    const formerCreatorDb = testEnv.authenticatedContext('formerCreator').firestore();
    const newOwnerDb = testEnv.authenticatedContext('newOwner').firestore();
    const activeStaffXferDb = testEnv.authenticatedContext('activeStaffXfer').firestore();
    const legacyCreatorDb = testEnv.authenticatedContext('legacyCreator').firestore();
    await assertFails(getDoc(doc(formerCreatorDb, 'medical_supplies', 'sup_lc_xfer')));
    await assertFails(getDoc(doc(formerCreatorDb, 'stock_movements', 'mov_lc_xfer')));
    await assertFails(getDoc(doc(formerCreatorDb, 'stock_movements', 'mov_lc_xfer_med')));
    await assertFails(getDocs(query(collection(formerCreatorDb, 'stock_movements'), where('familyId', '==', 'fam_lc_xfer'))));
    await assertFails(useTx(formerCreatorDb, 'formerCreator', 'fam_lc_xfer', 'sup_lc_xfer', 'mov_lc_xfer_bad', 1));
    await assertFails(undoTx(formerCreatorDb, 'formerCreator', 'mov_lc_xfer'));
    await assertSucceeds(getDoc(doc(newOwnerDb, 'medical_supplies', 'sup_lc_xfer')));
    await assertSucceeds(getDoc(doc(newOwnerDb, 'stock_movements', 'mov_lc_xfer')));
    await assertSucceeds(getDoc(doc(newOwnerDb, 'stock_movements', 'mov_lc_xfer_med')));
    await assertSucceeds(getDocs(query(collection(newOwnerDb, 'stock_movements'), where('familyId', '==', 'fam_lc_xfer'))));
    await assertSucceeds(getDocs(query(collection(activeStaffXferDb, 'stock_movements'), where('familyId', '==', 'fam_lc_xfer'))));
    await assertSucceeds(useTx(newOwnerDb, 'newOwner', 'fam_lc_xfer', 'sup_lc_xfer', 'mov_lc_xfer_ok', 1)); // 12 -> 11
    await assertSucceeds(getDoc(doc(legacyCreatorDb, 'medical_supplies', 'sup_lc_legacy')));
    await assertSucceeds(getDocs(query(collection(legacyCreatorDb, 'stock_movements'), where('familyId', '==', 'fam_lc_legacy'))));

    // 4c. Fixed: logical family delete (deleted: true) preserves history as read-only for owner; blocks ALL writes & undo; blocks non-owners
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'families', 'fam_lc_del'), { familyId: 'fam_lc_del', name: 'Fam Deleted', createdBy: 'delOwner', ownerId: 'delOwner', deleted: true });
      await setDoc(doc(db, 'medical_supplies', 'sup_lc_del'), makeSupply('sup_lc_del', 'fam_lc_del', 'delMember', 7));
      await setDoc(doc(db, 'stock_movements', 'mov_lc_del'), makeMov('mov_lc_del', 'fam_lc_del', 'delMember', 'sup_lc_del', 'uso_insumo', 'SALIDA', 1, 8, 7));
    });
    const delOwnerDb = testEnv.authenticatedContext('delOwner').firestore();
    const delMemberDb = testEnv.authenticatedContext('delMember').firestore();
    await assertFails(getDoc(doc(delMemberDb, 'medical_supplies', 'sup_lc_del')));
    await assertFails(getDoc(doc(delMemberDb, 'stock_movements', 'mov_lc_del')));
    await assertFails(getDocs(query(collection(delMemberDb, 'stock_movements'), where('familyId', '==', 'fam_lc_del'))));
    await assertSucceeds(getDoc(doc(delOwnerDb, 'medical_supplies', 'sup_lc_del')));
    await assertSucceeds(getDoc(doc(delOwnerDb, 'stock_movements', 'mov_lc_del')));
    await assertSucceeds(getDocs(query(collection(delOwnerDb, 'stock_movements'), where('familyId', '==', 'fam_lc_del'))));
    await assertFails(setDoc(doc(delOwnerDb, 'medical_supplies', 'sup_lc_del_new'), makeSupply('sup_lc_del_new', 'fam_lc_del', 'delOwner', 0)));
    await assertFails(useTx(delOwnerDb, 'delOwner', 'fam_lc_del', 'sup_lc_del', 'mov_lc_del_owner', 1));
    await assertFails(updateDoc(doc(delOwnerDb, 'medical_supplies', 'sup_lc_del'), { nombre: 'Renamed', updatedAt: Date.now() }));
    await assertFails(updateDoc(doc(delOwnerDb, 'medical_supplies', 'sup_lc_del'), { archived: true, deletedAt: Date.now(), deletedBy: 'delOwner', updatedAt: Date.now() }));
    await assertFails(undoTx(delOwnerDb, 'delOwner', 'mov_lc_del'));

    // 4d. Account deletion (users/{uid} deleted): personal supplies/history cannot be deleted and become inaccessible to other users
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'users', 'goneUser'), { userId: 'goneUser', name: 'Gone' });
      await setDoc(doc(db, 'medical_supplies', 'sup_gone_pers'), makeSupply('sup_gone_pers', '', 'goneUser', 9));
      await setDoc(doc(db, 'stock_movements', 'mov_gone_pers'), makeMov('mov_gone_pers', '', 'goneUser', 'sup_gone_pers', 'alta_insumo', 'ENTRADA', 9, 0, 9));
    });
    const goneDb = testEnv.authenticatedContext('goneUser').firestore();
    await assertFails(deleteDoc(doc(goneDb, 'medical_supplies', 'sup_gone_pers')));
    await assertFails(deleteDoc(doc(goneDb, 'stock_movements', 'mov_gone_pers')));
    await assertSucceeds(deleteDoc(doc(goneDb, 'users', 'goneUser')));
    await assertFails(getDoc(doc(adminDb, 'medical_supplies', 'sup_gone_pers')));
    await assertFails(getDoc(doc(adminDb, 'stock_movements', 'mov_gone_pers')));
  });

  it('blocks reading HIDDEN presence docs by other members on both get and list while allowing filtered list', async () => {
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    const adminDb = testEnv.authenticatedContext('adminA').firestore();
    const memberDb = testEnv.authenticatedContext('cuidadorStockA').firestore();
    const now = Date.now();

    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'family_chats', 'fam_A', 'presence', 'cuidadorStockA'), {
        uid: 'cuidadorStockA',
        familyId: 'fam_A',
        visibilityMode: 'HIDDEN',
        sessions: {},
        lastDisconnectedAtMillis: 0,
        isTyping: false,
        typingExpiresAtMillis: 0,
        updatedAtMillis: now
      });
      await setDoc(doc(db, 'family_chats', 'fam_A', 'presence', 'adminA'), {
        uid: 'adminA',
        familyId: 'fam_A',
        visibilityMode: 'ALL_FAMILIES',
        sessions: {},
        lastDisconnectedAtMillis: now - 120000,
        isTyping: false,
        typingExpiresAtMillis: 0,
        updatedAtMillis: now
      });
    });

    // Self can still read own HIDDEN presence doc
    await assertSucceeds(getDoc(doc(memberDb, 'family_chats', 'fam_A', 'presence', 'cuidadorStockA')));
    // Other member CANNOT get a HIDDEN presence doc directly
    await assertFails(getDoc(doc(ownerDb, 'family_chats', 'fam_A', 'presence', 'cuidadorStockA')));
    // Other member CAN get a visible (ALL_FAMILIES) presence doc
    await assertSucceeds(getDoc(doc(ownerDb, 'family_chats', 'fam_A', 'presence', 'adminA')));
    // Unfiltered collection list MUST FAIL because it could expose HIDDEN docs
    await assertFails(getDocs(collection(ownerDb, 'family_chats', 'fam_A', 'presence')));
    // Filtered list (matching ChatRepository.listenFamilyPresence) SUCCEEDS and omits HIDDEN user
    const visibleSnap = await assertSucceeds(getDocs(query(
      collection(ownerDb, 'family_chats', 'fam_A', 'presence'),
      where('visibilityMode', 'in', ['ALL_FAMILIES', 'CHAT_ONLY'])
    )));
    const visibleIds = visibleSnap.docs.map((d) => d.id);
    assert.ok(visibleIds.includes('adminA'));
    assert.ok(!visibleIds.includes('cuidadorStockA'));
  });

  // === TANDA 0A REGRESSION TESTS ===
  it('TANDA 0A-1: personal patients allow only owner read/create/update/delete; family patients respect patientsView/patientsManage', async () => {
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    const outsiderDb = testEnv.authenticatedContext('outsiderB').firestore();
    const readerDb = testEnv.authenticatedContext('readerA').firestore();
    const cuidadorNullDb = testEnv.authenticatedContext('cuidadorNullPermsA').firestore();

    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'patients', 'pat_pers_owner'), {
        patientId: 'pat_pers_owner', familyId: '', userId: 'ownerA', nombre: 'Personal A'
      });
      await setDoc(doc(db, 'patients', 'pat_fam_A'), {
        patientId: 'pat_fam_A', familyId: 'fam_A', userId: 'ownerA', nombre: 'Familiar A'
      });
      await setDoc(doc(db, 'families', 'fam_A', 'members', 'readerA'), {
        uid: 'readerA', role: 'readonly', name: 'Reader A',
        permissions: { patientsView: true, patientsManage: false, medView: true, treatView: true, stockView: true }
      });
    });

    // Outsider blocked from personal patient
    await assertFails(getDoc(doc(outsiderDb, 'patients', 'pat_pers_owner')));
    await assertFails(setDoc(doc(outsiderDb, 'patients', 'pat_spoof_1'), {
      patientId: 'pat_spoof_1', familyId: '', userId: 'ownerA', nombre: 'Spoof'
    }));
    await assertFails(setDoc(doc(outsiderDb, 'patients', 'pat_spoof_nouid'), {
      patientId: 'pat_spoof_nouid', familyId: '', nombre: 'NoUid'
    }));
    await assertFails(updateDoc(doc(outsiderDb, 'patients', 'pat_pers_owner'), { nombre: 'Hacked' }));
    await assertFails(deleteDoc(doc(outsiderDb, 'patients', 'pat_pers_owner')));

    // Owner full CRUD on personal patient, cannot reassign userId
    await assertSucceeds(setDoc(doc(ownerDb, 'patients', 'pat_pers_new'), {
      patientId: 'pat_pers_new', familyId: '', userId: 'ownerA', nombre: 'Nuevo Personal'
    }));
    await assertSucceeds(getDoc(doc(ownerDb, 'patients', 'pat_pers_owner')));
    await assertSucceeds(updateDoc(doc(ownerDb, 'patients', 'pat_pers_owner'), { nombre: 'Personal A Editado' }));
    await assertFails(updateDoc(doc(ownerDb, 'patients', 'pat_pers_owner'), { userId: 'outsiderB' }));
    await assertSucceeds(deleteDoc(doc(ownerDb, 'patients', 'pat_pers_new')));

    // Family patient: reader can read, cannot write/delete; cuidador with patientsManage can update; outsider cannot read/delete
    await assertSucceeds(getDoc(doc(readerDb, 'patients', 'pat_fam_A')));
    await assertFails(updateDoc(doc(readerDb, 'patients', 'pat_fam_A'), { nombre: 'Reader Hack' }));
    await assertFails(deleteDoc(doc(readerDb, 'patients', 'pat_fam_A')));
    await assertFails(deleteDoc(doc(outsiderDb, 'patients', 'pat_fam_A')));
    await assertSucceeds(updateDoc(doc(cuidadorNullDb, 'patients', 'pat_fam_A'), { nombre: 'Familiar A Editado' }));
    await assertSucceeds(deleteDoc(doc(ownerDb, 'patients', 'pat_fam_A')));
  });

  it('TANDA 0A-2: readonly cannot create or overwrite medication_log while writers still create pending logs', async () => {
    const readerDb = testEnv.authenticatedContext('readerA').firestore();
    const cuidadorNullDb = testEnv.authenticatedContext('cuidadorNullPermsA').firestore();
    const markerOnlyDb = testEnv.authenticatedContext('markerOnlyA').firestore();

    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'families', 'fam_A', 'members', 'markerOnlyA'), {
        uid: 'markerOnlyA',
        role: 'cuidador',
        name: 'Marker Only',
        permissions: { medView: true, treatView: true, medMarkTaken: true, medRevertAdministration: false }
      });
      await setDoc(doc(db, 'medication_log', 'log_pend_0a'), {
        logId: 'log_pend_0a', medicationId: 'tm_fam_A_active', scheduleId: 'sch_1', treatmentId: 'treat_A_active',
        familyId: 'fam_A', userId: 'ownerA', fecha: '2026-12-25', horaProgramada: '08:00',
        ventanaFin: '09:00', estado: 'pendiente', fueraDeHorario: false
      });
    });

    // Readonly blocked from creating pending or overwriting existing pending log
    await assertFails(setDoc(doc(readerDb, 'medication_log', 'log_reader_fail'), {
      logId: 'log_reader_fail', medicationId: 'tm_fam_A_active', scheduleId: 'sch_2', treatmentId: 'treat_A_active',
      familyId: 'fam_A', userId: 'readerA', fecha: '2026-12-25', horaProgramada: '12:00',
      ventanaFin: '13:00', estado: 'pendiente', fueraDeHorario: false,
      scheduledAtMillis: Date.UTC(2026, 11, 25, 16, 0, 0)
    }));
    await assertFails(updateDoc(doc(readerDb, 'medication_log', 'log_pend_0a'), {
      horaProgramada: '23:59', medicationName: 'Altered'
    }));

    // Writer with medMarkTaken (even without medRevertAdministration) CAN create pending daily log
    await assertSucceeds(setDoc(doc(markerOnlyDb, 'medication_log', 'log_marker_pend'), {
      logId: 'log_marker_pend', medicationId: 'tm_fam_A_active', scheduleId: 'sch_3', treatmentId: 'treat_A_active',
      familyId: 'fam_A', userId: 'markerOnlyA', fecha: '2026-12-25', horaProgramada: '14:00',
      ventanaFin: '15:00', estado: 'pendiente', fueraDeHorario: false,
      scheduledAtMillis: Date.UTC(2026, 11, 25, 18, 0, 0)
    }));
    // Writer without medRevertAdministration CANNOT overwrite an existing pending log
    await assertFails(updateDoc(doc(markerOnlyDb, 'medication_log', 'log_pend_0a'), {
      horaProgramada: '23:59'
    }));
    // Legacy cuidador CAN create pending daily log
    await assertSucceeds(setDoc(doc(cuidadorNullDb, 'medication_log', 'log_cuidador_pend'), {
      logId: 'log_cuidador_pend', medicationId: 'tm_fam_A_active', scheduleId: 'sch_4', treatmentId: 'treat_A_active',
      familyId: 'fam_A', userId: 'cuidadorNullPermsA', fecha: '2026-12-25', horaProgramada: '18:00',
      ventanaFin: '19:00', estado: 'pendiente', fueraDeHorario: false,
      scheduledAtMillis: Date.UTC(2026, 11, 25, 22, 0, 0)
    }));
  });

  it('TANDA 0A-3: medication_schedule requires treatment_medications created first', async () => {
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    await assertFails(setDoc(doc(ownerDb, 'medication_schedule', 'sch_order_fail'), {
      scheduleId: 'sch_order_fail', medicationId: 'tm_order_99', familyId: 'fam_A', horaProgramada: '08:00'
    }));
    await assertSucceeds(setDoc(doc(ownerDb, 'treatment_medications', 'tm_order_99'), {
      medicationId: 'tm_order_99', familyId: 'fam_A', treatmentId: 'treat_A_active', userId: 'ownerA', nombre: 'OrderMed', stockActual: 10
    }));
    await assertSucceeds(setDoc(doc(ownerDb, 'medication_schedule', 'sch_order_ok'), {
      scheduleId: 'sch_order_ok', medicationId: 'tm_order_99', familyId: 'fam_A', horaProgramada: '08:00'
    }));
  });

  it('TANDA 0A-4: atomic shopping receipt transaction re-reads shopRef and writes stock_movements without double credit', async () => {
    const cuidadorDb = testEnv.authenticatedContext('cuidadorNullPermsA').firestore();
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'shopping_list', 'shop_tx_1'), {
        itemId: 'shop_tx_1', userId: 'ownerA', familyId: 'fam_A',
        linkedMedicationId: 'tm_fam_A_active', linkedSourceType: 'TREATMENT_MEDICATION', linkedTreatmentId: 'treat_A_active',
        medicationTipo: 'pastilla', nombre: 'Levodopa', marcaComercial: '', cantidad: 2,
        descripcion: '', comprado: false, stockConfirmado: false, createdAt: 1000, updatedAt: 1000,
        purchaseUnit: 'unidad', inventoryUnit: 'unidad', unitsPerPurchase: 1, quantityToReceiveInventoryUnits: 0
      });
    });
    const confirmTx = async (movId) => {
      await runTransaction(cuidadorDb, async (tx) => {
        const shopRef = doc(cuidadorDb, 'shopping_list', 'shop_tx_1');
        const medRef = doc(cuidadorDb, 'treatment_medications', 'tm_fam_A_active');
        const shopSnap = await tx.get(shopRef);
        if (shopSnap.data().stockConfirmado) throw new Error('already confirmed');
        const medSnap = await tx.get(medRef);
        const prev = medSnap.data().stockActual;
        const next = prev + 2;
        tx.update(medRef, { stockActual: next });
        tx.set(doc(cuidadorDb, 'stock_movements', movId), {
          movementId: movId, familyId: 'fam_A', treatmentId: 'treat_A_active', medicationId: 'tm_fam_A_active',
          medicationName: 'Levodopa', fecha: '2026-12-25', hora: '08:00', accion: 'reposicion',
          cantidadModificada: 2, usuarioResponsable: 'Cuidador Legacy', estadoAnterior: String(prev), estadoNuevo: String(next),
          userId: 'cuidadorNullPermsA', tipoMovimiento: 'ENTRADA', observaciones: 'tx',
          timestampMillis: Date.now(), itemType: 'MEDICATION', unit: 'unidad', stockBefore: prev, stockAfter: next
        });
        tx.update(shopRef, { comprado: true, stockConfirmado: true, quantityToReceiveInventoryUnits: 2, updatedAt: Date.now() });
      });
    };
    await confirmTx('mov_shop_tx_1');
    await assert.rejects(() => confirmTx('mov_shop_tx_2'), /already confirmed/);
    const medSnap = await getDoc(doc(cuidadorDb, 'treatment_medications', 'tm_fam_A_active'));
    assert.equal(medSnap.data().stockActual, 32);
    const movSnap = await getDoc(doc(cuidadorDb, 'stock_movements', 'mov_shop_tx_1'));
    assert.equal(movSnap.exists(), true);
  });

  it('TANDA 0A-5: atomic dose take/revert persists stockDeducted and blocks duplicate personal tomado overwrite', async () => {
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    const outsiderDb = testEnv.authenticatedContext('outsiderB').firestore();
    const cuidadorDb = testEnv.authenticatedContext('cuidadorNullPermsA').firestore();
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      const txRecentMs = Math.floor((Date.now() - 3600000) / 60000) * 60000;
      await setDoc(doc(db, 'medication_log', 'log_p_dup'), {
        logId: 'log_p_dup', medicationId: 'med_personal_A', scheduleId: 's1', treatmentId: '',
        familyId: '', userId: 'ownerA', fecha: '2026-12-25', horaProgramada: '08:00',
        horaReal: '08:05', estado: 'tomado', fueraDeHorario: false, stockDeducted: 1,
        scheduledAtMillis: txRecentMs
      });
      await setDoc(doc(db, 'medication_log', 'log_tx_fam'), {
        logId: 'log_tx_fam', medicationId: 'tm_fam_A_active', scheduleId: 's2', treatmentId: 'treat_A_active',
        familyId: 'fam_A', userId: 'ownerA', fecha: '2026-12-25', horaProgramada: '08:00',
        ventanaFin: '09:00', estado: 'pendiente', fueraDeHorario: false,
        scheduledAtMillis: txRecentMs
      });
    });

    // Duplicate tomado -> tomado blocked even for personal owner; non-owner blocked from personal update
    await assertFails(updateDoc(doc(ownerDb, 'medication_log', 'log_p_dup'), { estado: 'tomado', horaReal: '08:10' }));
    await assertFails(updateDoc(doc(outsiderDb, 'medication_log', 'log_p_dup'), { estado: 'olvidado', userId: 'outsiderB' }));

    // Atomic take + revert on family log persists stockDeducted and restores exact amount
    await assertSucceeds(runTransaction(cuidadorDb, async (tx) => {
      const logRef = doc(cuidadorDb, 'medication_log', 'log_tx_fam');
      const medRef = doc(cuidadorDb, 'treatment_medications', 'tm_fam_A_active');
      const logSnap = await tx.get(logRef);
      const medSnap = await tx.get(medRef);
      assert.equal(logSnap.data().estado, 'pendiente');
      const prev = medSnap.data().stockActual;
      tx.update(logRef, { estado: 'tomado', horaReal: '08:05', userId: 'cuidadorNullPermsA', fueraDeHorario: false, razon: null, stockDeducted: 1.5 });
      tx.update(medRef, { stockActual: prev - 1.5 });
      tx.set(doc(cuidadorDb, 'stock_movements', 'mov_take_0a'), {
        movementId: 'mov_take_0a', familyId: 'fam_A', treatmentId: 'treat_A_active', medicationId: 'tm_fam_A_active',
        medicationName: 'Levodopa', fecha: '2026-12-25', hora: '08:05', accion: 'consumo',
        cantidadModificada: 1.5, usuarioResponsable: 'Cuidador Legacy', estadoAnterior: String(prev), estadoNuevo: String(prev - 1.5),
        logId: 'log_tx_fam', userId: 'cuidadorNullPermsA', tipoMovimiento: 'SALIDA', observaciones: 'take',
        timestampMillis: Date.now(), itemType: 'MEDICATION', stockBefore: prev, stockAfter: prev - 1.5
      });
    }));
    // Direct flip tomado -> olvidado (even with lastReversalReason) MUST be denied; must revert to pendiente
    await assertFails(updateDoc(doc(cuidadorDb, 'medication_log', 'log_tx_fam'), {
      estado: 'olvidado', horaReal: null, userId: 'cuidadorNullPermsA', fueraDeHorario: false, razon: 'Rev', lastReversalReason: 'Rev direct', stockDeducted: 0
    }));
    // Reversal to pendiente WITHOUT lastReversalReason or whitespace-only MUST be denied
    await assertFails(updateDoc(doc(cuidadorDb, 'medication_log', 'log_tx_fam'), {
      estado: 'pendiente', horaReal: null, userId: 'cuidadorNullPermsA', fueraDeHorario: false, razon: null, stockDeducted: 0
    }));
    await assertFails(updateDoc(doc(cuidadorDb, 'medication_log', 'log_tx_fam'), {
      estado: 'pendiente', horaReal: null, userId: 'cuidadorNullPermsA', fueraDeHorario: false, razon: null, lastReversalReason: '   ', stockDeducted: 0
    }));

    const firstRevAt = Date.now();
    await assertSucceeds(runTransaction(cuidadorDb, async (tx) => {
      const logRef = doc(cuidadorDb, 'medication_log', 'log_tx_fam');
      const medRef = doc(cuidadorDb, 'treatment_medications', 'tm_fam_A_active');
      const logSnap = await tx.get(logRef);
      const medSnap = await tx.get(medRef);
      const restore = logSnap.data().stockDeducted;
      assert.equal(restore, 1.5);
      const prev = medSnap.data().stockActual;
      tx.update(logRef, {
        estado: 'pendiente',
        horaReal: null,
        userId: 'cuidadorNullPermsA',
        fueraDeHorario: false,
        razon: null,
        missedSource: '',
        lastReversalReason: 'Marcada por error',
        lastReversalByUid: 'cuidadorNullPermsA',
        lastReversalAtMillis: firstRevAt,
        lastReversalFromState: 'TOMADO',
        lastReversalToState: 'PENDIENTE',
        stockDeducted: 0
      });
      tx.update(medRef, { stockActual: prev + restore });
      tx.set(doc(cuidadorDb, 'stock_movements', 'mov_rev_0a'), {
        movementId: 'mov_rev_0a', familyId: 'fam_A', treatmentId: 'treat_A_active', medicationId: 'tm_fam_A_active',
        medicationName: 'Levodopa', fecha: '2026-12-25', hora: '08:06', accion: 'reversion',
        cantidadModificada: restore, usuarioResponsable: 'Cuidador Legacy', estadoAnterior: String(prev), estadoNuevo: String(prev + restore),
        logId: 'log_tx_fam', revertsMovementId: 'mov_take_0a', userId: 'cuidadorNullPermsA', tipoMovimiento: 'ENTRADA', observaciones: 'Reversión de administración (TOMADO → PENDIENTE). Motivo: Marcada por error',
        timestampMillis: Date.now(), itemType: 'MEDICATION', stockBefore: prev, stockAfter: prev + restore
      });
    }));
    const finalMed = await getDoc(doc(cuidadorDb, 'treatment_medications', 'tm_fam_A_active'));
    assert.equal(finalMed.data().stockActual, 30);

    // Mark as missed (olvidado), verify direct flip olvidado -> tomado is denied, then revert olvidado -> pendiente (stock stays 30)
    await assertSucceeds(updateDoc(doc(cuidadorDb, 'medication_log', 'log_tx_fam'), {
      estado: 'olvidado', razon: 'No estaba', missedSource: 'MANUAL', userId: 'cuidadorNullPermsA'
    }));
    await assertFails(updateDoc(doc(cuidadorDb, 'medication_log', 'log_tx_fam'), {
      estado: 'tomado', horaReal: '08:10', userId: 'cuidadorNullPermsA', lastReversalReason: 'Rev direct', lastReversalAtMillis: firstRevAt + 1
    }));
    // Omitting fresh lastReversalReason/lastReversalAtMillis (trying to reuse stale values from prior reversal) MUST be denied
    await assertFails(updateDoc(doc(cuidadorDb, 'medication_log', 'log_tx_fam'), {
      estado: 'pendiente', horaReal: null, razon: null, missedSource: '', userId: 'cuidadorNullPermsA'
    }));
    await assertFails(updateDoc(doc(cuidadorDb, 'medication_log', 'log_tx_fam'), {
      estado: 'pendiente', horaReal: null, razon: null, missedSource: '', userId: 'cuidadorNullPermsA',
      lastReversalReason: 'Nuevo motivo sin timestamp nuevo', lastReversalAtMillis: firstRevAt
    }));
    await assertSucceeds(updateDoc(doc(cuidadorDb, 'medication_log', 'log_tx_fam'), {
      estado: 'pendiente', horaReal: null, razon: null, missedSource: '', userId: 'cuidadorNullPermsA',
      lastReversalReason: 'Se marcó omitida por error', lastReversalAtMillis: firstRevAt + 2,
      lastReversalFromState: 'NO TOMADO', lastReversalToState: 'PENDIENTE', stockDeducted: 0
    }));
    assert.equal((await getDoc(doc(cuidadorDb, 'treatment_medications', 'tm_fam_A_active'))).data().stockActual, 30);
  });

  it('CENTRALIZED INVENTORY: standalone create, non-negative stock, N:M links sharing one inventoryItemId, immutable link, and atomic cross-treatment stock', async () => {
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    const cuidadorDb = testEnv.authenticatedContext('cuidadorNullPermsA').firestore();
    const nowMs = Math.floor((Date.now() - 3600000) / 60000) * 60000;

    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'treatments', 'treat_A_second'), {
        treatmentId: 'treat_A_second', familyId: 'fam_A', userId: 'ownerA', ownerId: 'ownerA', createdBy: 'ownerA', estado: 'Activo'
      });
    });

    // Negative stock on create MUST be denied
    await assertFails(setDoc(doc(ownerDb, 'medications', 'inv_neg'), {
      medicationId: 'inv_neg', familyId: 'fam_A', userId: 'ownerA', nombre: 'Bad', stockCantidad: -1, stockDisponible: false, activo: true
    }));

    // Create centralized medication WITHOUT any treatment
    await assertSucceeds(setDoc(doc(ownerDb, 'medications', 'inv_ibu_shared'), {
      medicationId: 'inv_ibu_shared', familyId: 'fam_A', userId: 'ownerA', nombre: 'Ibuprofeno', concentracion: '400 mg',
      tipo: 'pastilla', stockCantidad: 20, stockMinimo: 5, stockDisponible: true, trackStock: true, activo: true, updatedAt: Date.now()
    }));

    // Negative stock on update MUST be denied
    await assertFails(updateDoc(doc(ownerDb, 'medications', 'inv_ibu_shared'), { stockCantidad: -2, stockDisponible: false }));

    // Link TWO distinct treatments to the SAME centralized inventoryItemId
    await assertSucceeds(setDoc(doc(cuidadorDb, 'treatment_medications', 'link_tr1'), {
      medicationId: 'link_tr1', inventoryItemId: 'inv_ibu_shared', familyId: 'fam_A', treatmentId: 'treat_A_active',
      userId: 'cuidadorNullPermsA', nombre: 'Ibuprofeno', dosis: 1, cantidadPorToma: 1, stockActual: 20, archived: false
    }));
    await assertSucceeds(setDoc(doc(cuidadorDb, 'treatment_medications', 'link_tr2'), {
      medicationId: 'link_tr2', inventoryItemId: 'inv_ibu_shared', familyId: 'fam_A', treatmentId: 'treat_A_second',
      userId: 'cuidadorNullPermsA', nombre: 'Ibuprofeno', dosis: 2, cantidadPorToma: 2, stockActual: 20, archived: false
    }));

    // Re-pointing inventoryItemId on an existing link MUST be denied
    await assertFails(updateDoc(doc(ownerDb, 'treatment_medications', 'link_tr1'), { inventoryItemId: 'other_med' }));

    // Seed two pending logs for link_tr1 and link_tr2
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'medication_log', 'log_c_1'), {
        logId: 'log_c_1', medicationId: 'link_tr1', scheduleId: 's1', treatmentId: 'treat_A_active',
        familyId: 'fam_A', userId: 'ownerA', fecha: '2026-12-25', horaProgramada: '08:00',
        estado: 'pendiente', fueraDeHorario: false, scheduledAtMillis: nowMs
      });
      await setDoc(doc(db, 'medication_log', 'log_c_2'), {
        logId: 'log_c_2', medicationId: 'link_tr2', scheduleId: 's2', treatmentId: 'treat_A_second',
        familyId: 'fam_A', userId: 'ownerA', fecha: '2026-12-25', horaProgramada: '09:00',
        estado: 'pendiente', fueraDeHorario: false, scheduledAtMillis: nowMs
      });
    });

    // Take 1 from treatment 1 (20 -> 19) and 2 from treatment 2 (19 -> 17) against the single inv_ibu_shared doc
    await assertSucceeds(runTransaction(cuidadorDb, async (tx) => {
      const lRef = doc(cuidadorDb, 'medication_log', 'log_c_1');
      const tmSnap = await tx.get(doc(cuidadorDb, 'treatment_medications', 'link_tr1'));
      const invRef = doc(cuidadorDb, 'medications', tmSnap.data().inventoryItemId);
      const invSnap = await tx.get(invRef);
      const next = invSnap.data().stockCantidad - 1;
      tx.update(lRef, { estado: 'tomado', horaReal: '08:05', userId: 'cuidadorNullPermsA', fueraDeHorario: false, razon: null, stockDeducted: 1, inventoryItemId: 'inv_ibu_shared' });
      tx.update(invRef, { stockCantidad: next, stockDisponible: next > 0, updatedAt: Date.now() });
      tx.set(doc(cuidadorDb, 'stock_movements', 'mov_c_1'), {
        movementId: 'mov_c_1', familyId: 'fam_A', treatmentId: 'treat_A_active', medicationId: 'inv_ibu_shared',
        medicationName: 'Ibuprofeno', fecha: '2026-12-25', hora: '08:05', accion: 'consumo', cantidadModificada: 1,
        usuarioResponsable: 'Cuidador', estadoAnterior: '20', estadoNuevo: '19', logId: 'log_c_1',
        userId: 'cuidadorNullPermsA', tipoMovimiento: 'SALIDA', observaciones: 'take', timestampMillis: Date.now(),
        itemType: 'MEDICATION', stockBefore: 20, stockAfter: 19
      });
    }));
    await assertSucceeds(runTransaction(cuidadorDb, async (tx) => {
      const lRef = doc(cuidadorDb, 'medication_log', 'log_c_2');
      const tmSnap = await tx.get(doc(cuidadorDb, 'treatment_medications', 'link_tr2'));
      const invRef = doc(cuidadorDb, 'medications', tmSnap.data().inventoryItemId);
      const invSnap = await tx.get(invRef);
      const next = invSnap.data().stockCantidad - 2;
      tx.update(lRef, { estado: 'tomado', horaReal: '09:05', userId: 'cuidadorNullPermsA', fueraDeHorario: false, razon: null, stockDeducted: 2, inventoryItemId: 'inv_ibu_shared' });
      tx.update(invRef, { stockCantidad: next, stockDisponible: next > 0, updatedAt: Date.now() });
    }));
    assert.equal((await getDoc(doc(ownerDb, 'medications', 'inv_ibu_shared'))).data().stockCantidad, 17);

    // Revert treatment 1 back to pendiente (17 -> 18) with mandatory reason and fresh timestamp
    await assertSucceeds(runTransaction(cuidadorDb, async (tx) => {
      const lRef = doc(cuidadorDb, 'medication_log', 'log_c_1');
      const lSnap = await tx.get(lRef);
      const invRef = doc(cuidadorDb, 'medications', lSnap.data().inventoryItemId);
      const invSnap = await tx.get(invRef);
      const next = invSnap.data().stockCantidad + lSnap.data().stockDeducted;
      tx.update(lRef, {
        estado: 'pendiente', horaReal: null, razon: null, missedSource: '', stockDeducted: 0,
        lastReversalReason: 'Dosis no administrada', lastReversalAtMillis: Date.now() + 5,
        lastReversalFromState: 'TOMADO', lastReversalToState: 'PENDIENTE'
      });
      tx.update(invRef, { stockCantidad: next, stockDisponible: next > 0, updatedAt: Date.now() + 5 });
    }));
    assert.equal((await getDoc(doc(ownerDb, 'medications', 'inv_ibu_shared'))).data().stockCantidad, 18);
  });

  it('AUTO_24H: enforces server-time 24h lock, narrow idempotent auto-closure, stock 0 safety, and legacy exclusion', async () => {
    const cuidadorDb = testEnv.authenticatedContext('cuidadorNullPermsA').firestore();
    const readerDb = testEnv.authenticatedContext('readerA').firestore();
    const ownerDb = testEnv.authenticatedContext('ownerA').firestore();
    const nowMs = Date.now();
    const activation = 1798175780059;
    // Use timestamps guaranteed > activation and either < 24h or > 24h relative to emulator request.time
    const withinSched = Math.max(activation + 1000, nowMs - (23 * 3600 * 1000));
    const expiredSched = Math.max(activation + 1000, nowMs - (25 * 3600 * 1000));
    // Ensure expiredSched really is >= 24h ago even if system clock matches activation exactly
    const canTestExpiredWithActivation = (nowMs - activation) >= 86400000 + 5000;

    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'medication_log', 'log_within_24h'), {
        logId: 'log_within_24h', medicationId: 'tm_fam_A_active', scheduleId: 's1', treatmentId: 'treat_A_active',
        familyId: 'fam_A', userId: 'ownerA', fecha: '2026-12-25', horaProgramada: '08:00',
        estado: 'pendiente', fueraDeHorario: false, scheduledAtMillis: withinSched
      });
      await setDoc(doc(db, 'medication_log', 'log_legacy_no_sched'), {
        logId: 'log_legacy_no_sched', medicationId: 'tm_fam_A_active', scheduleId: 's2', treatmentId: 'treat_A_active',
        familyId: 'fam_A', userId: 'ownerA', fecha: '2026-12-20', horaProgramada: '08:00',
        estado: 'pendiente', fueraDeHorario: false
      });
      if (canTestExpiredWithActivation) {
        await setDoc(doc(db, 'medication_log', 'log_expired_pend'), {
          logId: 'log_expired_pend', medicationId: 'tm_fam_A_active', scheduleId: 's3', treatmentId: 'treat_A_active',
          familyId: 'fam_A', userId: 'ownerA', fecha: '2026-12-24', horaProgramada: '08:00',
          estado: 'pendiente', fueraDeHorario: false, scheduledAtMillis: expiredSched
        });
        await setDoc(doc(db, 'medication_log', 'log_expired_taken'), {
          logId: 'log_expired_taken', medicationId: 'tm_fam_A_active', scheduleId: 's4', treatmentId: 'treat_A_active',
          familyId: 'fam_A', userId: 'ownerA', fecha: '2026-12-24', horaProgramada: '08:00',
          estado: 'tomado', horaReal: '08:10', fueraDeHorario: false, scheduledAtMillis: expiredSched
        });
      }
    });

    // Within 24h: AUTO_24H premature closure MUST FAIL; manual mark tomado SUCCEEDS; forging scheduledAtMillis FAILS
    await assertFails(updateDoc(doc(cuidadorDb, 'medication_log', 'log_within_24h'), {
      estado: 'olvidado', razon: 'Automático: no se registró en 24 h', missedSource: 'AUTO_24H',
      autoClosedAtMillis: nowMs, autoClosedBy: 'auto_24h_client', stockDeducted: 0
    }));
    await assertFails(updateDoc(doc(cuidadorDb, 'medication_log', 'log_within_24h'), {
      scheduledAtMillis: withinSched + 86400000
    }));
    await assertSucceeds(updateDoc(doc(cuidadorDb, 'medication_log', 'log_within_24h'), {
      estado: 'tomado', horaReal: '08:05', userId: 'cuidadorNullPermsA'
    }));

    // Legacy doc without scheduledAtMillis CANNOT be auto-closed
    await assertFails(updateDoc(doc(cuidadorDb, 'medication_log', 'log_legacy_no_sched'), {
      estado: 'olvidado', razon: 'Automático: no se registró en 24 h', missedSource: 'AUTO_24H',
      autoClosedAtMillis: nowMs, autoClosedBy: 'auto_24h_client', stockDeducted: 0
    }));

    if (canTestExpiredWithActivation) {
      // After 24h: cannot mark tomado, cannot undo existing tomado
      await assertFails(updateDoc(doc(cuidadorDb, 'medication_log', 'log_expired_pend'), {
        estado: 'tomado', horaReal: '08:05', userId: 'cuidadorNullPermsA'
      }));
      await assertFails(updateDoc(doc(ownerDb, 'medication_log', 'log_expired_taken'), {
        estado: 'olvidado', razon: 'Undo', horaReal: null
      }));
      // Readonly cannot execute auto-closure
      await assertFails(updateDoc(doc(readerDb, 'medication_log', 'log_expired_pend'), {
        estado: 'olvidado', razon: 'Automático: no se registró en 24 h', missedSource: 'AUTO_24H',
        autoClosedAtMillis: nowMs, autoClosedBy: 'auto_24h_client', stockDeducted: 0
      }));
      // Authorized writer CAN auto-close once with stockDeducted=0 and allowed reason
      await assertSucceeds(updateDoc(doc(cuidadorDb, 'medication_log', 'log_expired_pend'), {
        estado: 'olvidado', razon: 'Automático: medicamento agotado', missedSource: 'AUTO_24H',
        autoClosedAtMillis: nowMs, autoClosedBy: 'auto_24h_client', stockDeducted: 0
      }));
      // Second auto-close MUST fail (no duplicates)
      await assertFails(updateDoc(doc(cuidadorDb, 'medication_log', 'log_expired_pend'), {
        estado: 'olvidado', razon: 'Automático: no se registró en 24 h', missedSource: 'AUTO_24H',
        autoClosedAtMillis: nowMs + 1000, autoClosedBy: 'auto_24h_client', stockDeducted: 0
      }));
    }
  });
});
