import { app, auth } from "./firebase-auth.js";
import { getFirestore, collection, getDocs, query, where, orderBy } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-firestore.js";
import { getFunctions, httpsCallable } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-functions.js";

const db = getFirestore();
const functions = getFunctions(app);
const uid = () => {
    if (!auth.currentUser) throw new Error("Firebase sign-in is required.");
    return auth.currentUser.uid;
};
const callable = name => httpsCallable(functions, name);
const dateNow = () => new Date().toISOString().slice(0, 10);

function toMedicationItem(snapshot) {
    const data = snapshot.data();
    const expired = String(data.expiryDate || "") < dateNow();
    const expiringSoon = !expired && Number.isFinite(Date.parse(data.expiryDate))
        && (Date.parse(data.expiryDate) - Date.now()) <= 30 * 86400000;
    const low = Number(data.quantity || 0) <= Number(data.lowStockThreshold || 0);
    const status = expired ? "EXPIRED" : expiringSoon ? "EXPIRING_SOON" : low ? "LOW_STOCK" : "OK";
    return {
        id: snapshot.id,
        product_name: data.productName || "",
        batch_number: data.batchNumber || "",
        quantity: Number(data.quantity || 0),
        unit: data.unit || "",
        expiry_date: data.expiryDate || "",
        supplier: data.supplier || "",
        low_stock_threshold: Number(data.lowStockThreshold || 0),
        status,
        is_expired: expired,
        is_expiring_soon: expiringSoon,
        is_low_stock: low
    };
}

export async function listMyMedicationStocks() {
    const userId = uid();
    const result = await getDocs(query(
        collection(db, "medicationStocks"),
        where("ownerUid", "==", userId)
    ));
    return result.docs.map(toMedicationItem).sort((a, b) => a.expiry_date.localeCompare(b.expiry_date));
}

export async function createMyMedicationStock(input) {
    uid();
    const result = await callable("createMedicationStock")({
        productName: input.product_name,
        batchNumber: input.batch_number,
        quantity: Number(input.quantity),
        unit: input.unit,
        expiryDate: input.expiry_date,
        supplier: input.supplier || null,
        lowStockThreshold: Number(input.low_stock_threshold || 0)
    });
    return result.data;
}

export async function updateMyMedicationStock(stockId, input) {
    uid();
    const result = await callable("updateMedicationStock")({
        stockId,
        productName: input.product_name,
        batchNumber: input.batch_number,
        unit: input.unit,
        expiryDate: input.expiry_date,
        supplier: input.supplier || null,
        lowStockThreshold: Number(input.low_stock_threshold || 0)
    });
    return result.data;
}

export async function adjustMyMedicationStock(stockId, type, quantityDelta, note) {
    uid();
    const result = await callable("adjustMedicationStock")({
        stockId,
        type,
        quantityDelta: Number(quantityDelta),
        note: note || null
    });
    return result.data;
}

export async function listMyMedicationMovements(stockId) {
    uid();
    const result = await getDocs(query(
        collection(db, "medicationStocks", stockId, "movements"),
        where("ownerUid", "==", uid())
    ));
    return result.docs.map(snapshot => {
        const data = snapshot.data();
        return {
            id: snapshot.id,
            type: data.type || "",
            quantity_delta: Number(data.quantityDelta || 0),
            quantity_after: Number(data.quantityAfter || 0),
            note: data.note || "",
            changed_at: data.changedAt?.toDate?.().toISOString?.() || ""
        };
    }).sort((a, b) => b.changed_at.localeCompare(a.changed_at));
}
