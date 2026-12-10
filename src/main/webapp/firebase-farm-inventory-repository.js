import { app, auth } from "./firebase-auth.js";
import { getFirestore, collection, getDocs, query, where } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-firestore.js";
import { getFunctions, httpsCallable } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-functions.js";

const db = getFirestore();
const functions = getFunctions(app);
const uid = () => {
    if (!auth.currentUser) throw new Error("Firebase sign-in is required.");
    return auth.currentUser.uid;
};
const call = name => httpsCallable(functions, name);

export async function listMyFarmInventory() {
    const userId = uid();
    const result = await getDocs(query(collection(db, "farmInventoryItems"), where("ownerUid", "==", userId)));
    return result.docs.map(snapshot => {
        const data = snapshot.data();
        const quantity = Number(data.quantity || 0);
        const reorderLevel = Number(data.reorderLevel || 0);
        const expiryDate = data.expiryDate || "";
        const expired = !!expiryDate && expiryDate < new Date().toISOString().slice(0, 10);
        return {
            id: snapshot.id, name: data.name || "", category: data.category || "FEED",
            unit: data.unit || "", quantity, reorder_level: reorderLevel,
            supplier: data.supplier || "", expiry_date: expiryDate,
            status: expired ? "EXPIRED" : quantity <= reorderLevel ? "LOW_STOCK" : "IN_STOCK"
        };
    }).sort((a, b) => a.name.localeCompare(b.name));
}
export async function createFarmInventoryItem(input) {
    uid();
    const result = await call("createFarmInventoryItem")({
        name: input.name, category: input.category, unit: input.unit,
        openingQuantity: Number(input.opening_quantity || 0),
        reorderLevel: Number(input.reorder_level || 0),
        supplier: input.supplier || null, expiryDate: input.expiry_date || null
    });
    return result.data;
}
export async function updateFarmInventoryItem(itemId, input) {
    uid();
    const result = await call("updateFarmInventoryItem")({
        itemId, name: input.name, category: input.category, unit: input.unit,
        reorderLevel: Number(input.reorder_level || 0),
        supplier: input.supplier || null, expiryDate: input.expiry_date || null
    });
    return result.data;
}
export async function recordFarmInventoryMovement(itemId, type, quantityDelta, note, campId, groupId) {
    uid();
    const result = await call("recordFarmInventoryMovement")({
        itemId, type, quantityDelta: Number(quantityDelta), note: note || null,
        campId: campId || null, groupId: groupId || null
    });
    return result.data;
}
export async function listFarmInventoryMovements(itemId) {
    const userId = uid();
    const result = await getDocs(query(
        collection(db, "farmInventoryItems", itemId, "movements"),
        where("ownerUid", "==", userId)
    ));
    return result.docs.map(snapshot => {
        const data = snapshot.data();
        return {
            id: snapshot.id, type: data.type || "",
            delta: Number(data.quantityDelta || 0),
            balance: Number(data.quantityAfter || 0),
            note: data.note || "", camp_id: data.campId || "",
            group_id: data.groupId || "",
            changed_at: data.changedAt?.toDate?.().toISOString?.() || ""
        };
    }).sort((a, b) => b.changed_at.localeCompare(a.changed_at));
}
