import { app, auth } from "./firebase-auth.js";
import { getFirestore, collection, doc, getDocs, query, where } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-firestore.js";
import { getFunctions, httpsCallable } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-functions.js";

const db = getFirestore();
const functions = getFunctions(app);
const uid = () => {
    if (!auth.currentUser) throw new Error("Firebase sign-in is required.");
    return auth.currentUser.uid;
};
const money = value => {
    const minor = Number(value || 0);
    return (minor / 100).toFixed(2);
};
const financePayload = input => ({
    type: input.type,
    transactionDate: input.transaction_date,
    amount: String(input.amount),
    currency: input.currency || "ZAR",
    category: input.category,
    description: input.description || null,
    paymentMethod: input.payment_method || null,
    supplier: input.supplier || null,
    livestockId: input.livestock_id || null
});

export async function listMyFinanceTransactions(filters = {}) {
    const userId = uid();
    const snapshot = await getDocs(query(collection(db, "financeTransactions"), where("ownerUid", "==", userId)));
    const transactions = snapshot.docs.map(item => {
        const d = item.data();
        return {
            id: item.id, type: d.type, transaction_date: d.transactionDate,
            amount: money(d.amountMinor), currency: d.currency, category: d.category,
            description: d.description || "", payment_method: d.paymentMethod || "",
            supplier: d.supplier || "", livestock_id: d.livestockId || null,
            owner_email: auth.currentUser?.email || ""
        };
    }).filter(item =>
        (!filters.from || item.transaction_date >= filters.from)
        && (!filters.to || item.transaction_date <= filters.to)
        && (!filters.type || item.type === filters.type.toUpperCase())
        && (!filters.category || item.category.toLowerCase() === filters.category.toLowerCase())
    ).sort((a, b) => b.transaction_date.localeCompare(a.transaction_date));

    const categories = [...new Set(transactions.map(item => item.category))].sort();
    const totals = {};
    for (const item of transactions) {
        const bucket = totals[item.currency] ||= { incomeMinor: 0, expensesMinor: 0 };
        const minor = Math.round(Number(item.amount) * 100);
        if (item.type === "INCOME") bucket.incomeMinor += minor;
        else bucket.expensesMinor += minor;
    }
    const totalsByCurrency = Object.fromEntries(Object.entries(totals).map(([currency, value]) => [
        currency, {
            income: money(value.incomeMinor),
            expenses: money(value.expensesMinor),
            net: money(value.incomeMinor - value.expensesMinor)
        }
    ]));
    return {
        transactions,
        totals_by_currency: totalsByCurrency,
        transaction_count: transactions.length,
        categories,
        farm_options: [],
        filters: { ...filters, farm_owner: "ALL" }
    };
}

export async function createMyFinanceTransaction(input) {
    const result = await httpsCallable(functions, "createFarmTransaction")(financePayload(input));
    return result.data.id;
}
export async function updateMyFinanceTransaction(id, input) {
    await httpsCallable(functions, "updateFarmTransaction")({
        transactionId: id, ...financePayload(input)
    });
}
export async function deleteMyFinanceTransaction(id) {
    await httpsCallable(functions, "deleteFarmTransaction")({ transactionId: id });
}
export async function listMyFinanceAllocations(transactionId) {
    const userId = uid();
    const snapshot = await getDocs(query(collection(db, "financeAllocations"), where("ownerUid", "==", userId)));
    return snapshot.docs.filter(item => item.data().transactionId === transactionId).map(item => ({
        id: item.id,
        livestock_id: item.data().livestockId,
        amount: money(item.data().amountMinor)
    }));
}
export async function replaceMyFinanceAllocations(transactionId, allocations) {
    await httpsCallable(functions, "replaceFarmTransactionAllocations")({
        transactionId,
        allocations: allocations.map(item => ({
            livestockId: item.livestock_id,
            amount: String(item.amount)
        }))
    });
}
