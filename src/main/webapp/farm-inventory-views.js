let farmInventoryRepository = null;
let farmInventoryItems = [];

async function loadFarmInventory() {
    const root = document.getElementById("farm-inventory-rows");
    if (!root) return;
    root.innerHTML = '<tr><td colspan="7" class="text-muted text-center py-4">Loading inventory…</td></tr>';
    try {
        if (typeof getFirebaseAnimalRepository !== "function" || !(await getFirebaseAnimalRepository())) {
            throw new Error("Farm inventory is available after signing in with your Firebase account.");
        }
        farmInventoryRepository = await import("./firebase-farm-inventory-repository.js");
        farmInventoryItems = await farmInventoryRepository.listMyFarmInventory();
        renderFarmInventory();
    } catch (error) {
        root.innerHTML = "";
        const row = document.createElement("tr");
        const cell = document.createElement("td");
        cell.colSpan = 7; cell.className = "text-danger text-center py-4"; cell.textContent = error.message;
        row.appendChild(cell); root.appendChild(row);
    }
}
function renderFarmInventory() {
    const root = document.getElementById("farm-inventory-rows");
    root.innerHTML = "";
    if (!farmInventoryItems.length) {
        const row = document.createElement("tr"), cell = document.createElement("td");
        cell.colSpan = 7; cell.className = "text-muted text-center py-4";
        cell.textContent = "No feed or farm supplies recorded yet."; row.appendChild(cell); root.appendChild(row); return;
    }
    farmInventoryItems.forEach(item => {
        const row = document.createElement("tr");
        [item.name, item.category.replaceAll("_", " "), `${item.quantity} ${item.unit}`,
            item.reorder_level, item.supplier || "—", item.expiry_date || "—"].forEach(value => {
            const cell = document.createElement("td"); cell.textContent = String(value); row.appendChild(cell);
        });
        const actions = document.createElement("td"); actions.className = "text-end";
        const badge = document.createElement("span");
        badge.className = "badge me-2 " + (item.status === "EXPIRED" ? "bg-danger" : item.status === "LOW_STOCK" ? "bg-warning text-dark" : "bg-success");
        badge.textContent = item.status.replaceAll("_", " "); actions.appendChild(badge);
        [["Receive", "RECEIPT"], ["Use", "USAGE"], ["Adjust", "ADJUSTMENT"], ["Waste", "WASTAGE"]].forEach(([label, type]) => {
            const button = document.createElement("button");
            button.className = "btn btn-sm btn-outline-secondary me-1"; button.textContent = label;
            button.addEventListener("click", () => recordFarmInventoryMovement(item, type)); actions.appendChild(button);
        });
        row.appendChild(actions); root.appendChild(row);
    });
}
async function saveFarmInventoryItem() {
    const button = document.getElementById("save-farm-inventory-btn");
    button.disabled = true;
    try {
        const input = {
            name: document.getElementById("farm-inventory-name").value.trim(),
            category: document.getElementById("farm-inventory-category").value,
            unit: document.getElementById("farm-inventory-unit").value.trim(),
            opening_quantity: Number(document.getElementById("farm-inventory-opening").value || 0),
            reorder_level: Number(document.getElementById("farm-inventory-reorder").value || 0),
            supplier: document.getElementById("farm-inventory-supplier").value.trim(),
            expiry_date: document.getElementById("farm-inventory-expiry").value
        };
        if (!input.name || !input.unit || !Number.isFinite(input.opening_quantity) || input.opening_quantity < 0
            || !Number.isFinite(input.reorder_level) || input.reorder_level < 0) throw new Error("Enter a name, unit and valid non-negative quantities.");
        await farmInventoryRepository.createFarmInventoryItem(input);
        document.getElementById("farm-inventory-form").reset();
        showAlert("Inventory item created.", "success"); await loadFarmInventory();
    } catch (error) { showAlert(error.message, "danger"); }
    finally { button.disabled = false; }
}
async function recordFarmInventoryMovement(item, type) {
    const raw = window.prompt(`${type.replaceAll("_", " ")} quantity for ${item.name} (${item.unit})`);
    if (raw === null) return;
    const amount = Number(raw);
    if (!Number.isFinite(amount) || amount <= 0) { showAlert("Enter a quantity greater than zero.", "danger"); return; }
    const note = window.prompt("Reason / reference (optional)") || "";
    const campId = type === "USAGE" ? (window.prompt("Camp ID (optional)") || "") : "";
    const groupId = type === "USAGE" ? (window.prompt("Group ID (optional)") || "") : "";
    const adjustment = type === "ADJUSTMENT" ? window.prompt("Signed adjustment delta (+/-)", String(amount)) : null;
    if (type === "ADJUSTMENT" && adjustment === null) return;
    const delta = type === "RECEIPT" ? amount : type === "ADJUSTMENT" ? Number(adjustment) : -amount;
    if (!Number.isFinite(delta) || delta === 0) { showAlert("Enter a non-zero adjustment.", "danger"); return; }
    try {
        await farmInventoryRepository.recordFarmInventoryMovement(item.id, type, delta, note, campId, groupId);
        showAlert("Inventory movement recorded.", "success"); await loadFarmInventory();
    } catch (error) { showAlert(error.message, "danger"); }
}
