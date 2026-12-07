function checkSaveSuccess() {
    const params = new URLSearchParams(window.location.search);
    if (params.get('saved') === '1') {
        showAlert('Record saved successfully!', 'success');
        if (window.history.replaceState) {
            window.history.replaceState({}, document.title, window.location.pathname);
        }
    }
}

function formatPrice(price) {
    if (price === null || price === undefined || price === '') return 'N/A';
    return `R ${Number(price).toLocaleString()}`;
}

function round1(value) {
    return Math.round(value * 10) / 10;
}

function setText(id, value) {
    const el = document.getElementById(id);
    if (el) el.textContent = value;
}

function debounce(func, delay) {
    let timeoutId;
    return function () {
        clearTimeout(timeoutId);
        timeoutId = setTimeout(func, delay);
    };
}

/* ---------------- XLSX export (Reports) ---------------- */

function xlsxCell(value) {
    let text = value === null || value === undefined ? '' : String(value);
    if (/^[\s\u0000-\u001f]*[=+\-@]/.test(text)) text = "'" + text;
    return text;
}

function downloadXlsx(filename, headers, rows) {
    const data = [headers.map(xlsxCell), ...rows.map(row => row.map(xlsxCell))];
    const worksheet = XLSX.utils.aoa_to_sheet(data);
    worksheet['!cols'] = headers.map((header, index) => ({
        wch: Math.max(String(header).length, ...rows.map(row => xlsxCell(row[index]).length)) + 2
    }));
    const workbook = XLSX.utils.book_new();
    XLSX.utils.book_append_sheet(workbook, worksheet, 'Report');
    XLSX.writeFile(workbook, `${filename}-${new Date().toISOString().slice(0, 10)}.xlsx`);
}

function animalXlsxRows(animals) {
    return animals.map(a => [
        a.id_tag || a.id,
        a.species,
        a.breed,
        calculateAgeFromDateOfBirth(a.date_of_birth) ?? a.age ?? '',
        a.weight,
        a.gender,
        a.health_status,
        a.vaccination_status || '',
        a.location || '',
        a.price ?? '',
        animalStatus(a),
        a.created_by || '',
        a.created_at ? new Date(a.created_at).toLocaleDateString() : ''
    ]);
}

function exportAnimalsXlsx(animals, filename) {
    if (!animals || animals.length === 0) {
        showAlert('There is no data to export.', 'warning');
        return;
    }
    downloadXlsx(filename,
        ['ID Tag', 'Species', 'Breed', 'Age', 'Weight (kg)', 'Gender', 'Health Status',
            'Vaccination', 'Location', 'Price (R)', 'Status', 'Owner', 'Registered'],
        animalXlsxRows(animals));
}

async function exportAnimalReport(status, filename) {
    try {
        const animals = await loadAllByStatus(status);
        exportAnimalsXlsx(currentUser.role === 'ADMIN' ? animals : animals.filter(isOwnAnimal), filename);
    } catch (error) {
        showAlert('Could not load animal records for export.', 'danger');
    }
}

async function exportPurchaseRequestsXlsx() {
    if (!currentUser || currentUser.role === 'BUYER') return;
    try {
        const response = await fetch('/api/purchases/pending');
        if (!response.ok) throw new Error('Could not load purchase requests');
        const requests = await response.json();
        if (requests.length === 0) {
            showAlert('There are no pending purchase requests to export.', 'warning');
            return;
        }
        downloadXlsx('purchase-requests',
            ['Animal', 'Buyer', 'Buyer Email', 'Offer Price (R)', 'Status', 'Requested'],
            requests.map(r => [
                r.animal_summary || r.livestock_id,
                r.buyer_name || '',
                r.buyer_email || '',
                r.price ?? '',
                r.status || '',
                r.created_at ? new Date(r.created_at).toLocaleString() : ''
            ]));
    } catch (error) {
        showAlert(error.message, 'danger');
    }
}


// Bind row-level actions consistently across dashboard tables.
function bindRowActions(tableBody, handlers) {
    if (!tableBody) return;
    Object.entries(handlers).forEach(([action, handler]) => {
        tableBody.querySelectorAll(`[data-action="${action}"]`).forEach(button => {
            button.addEventListener('click', () => handler(button.dataset.id));
        });
    });
}
