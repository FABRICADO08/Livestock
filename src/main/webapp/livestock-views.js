
let firebaseAnimalRepositoryPromise = null;

async function getFirebaseAnimalRepository() {
    if (!currentUser || currentUser.role !== "USER") return null;
    try {
        const repository = await (firebaseAnimalRepositoryPromise ||= import("./firebase-animal-repository.js"));
        const [{ auth }, { onAuthStateChanged }] = await Promise.all([
            import("./firebase-auth.js"),
            import("https://www.gstatic.com/firebasejs/12.6.0/firebase-auth.js")
        ]);
        const user = auth.currentUser || await new Promise(resolve => {
            let unsubscribe = () => {};
            unsubscribe = onAuthStateChanged(auth, value => {
                unsubscribe();
                resolve(value);
            }, () => resolve(null));
        });
        if (!user?.email || !currentUser.email
            || user.email.trim().toLowerCase() !== currentUser.email.trim().toLowerCase()) return null;
        return repository;
    } catch (error) {
        console.info("Firebase herd access is not active on this deployment:", error.message);
        return null;
    }
}

async function listFirebaseAnimals(repository) {
    const records = await repository.listMyAnimals();
    return Promise.all(records.map(async animal => ({
        ...mapFirebaseAnimal(animal),
        photo_urls: (await Promise.all((animal.photoPaths || []).map(path =>
            repository.getAnimalPhotoUrl(path).catch(() => null)
        ))).filter(Boolean)
    })));
}

function mapFirebaseAnimal(animal) {
    const dateValue = value => value?.toDate ? value.toDate().toISOString() : (value || null);
    return {
        ...animal,
        firebaseOwned: true,
        health_status: animal.healthStatus || "Unknown",
        date_of_birth: animal.dateOfBirth || "",
        acquisition_date: animal.acquisitionDate || "",
        production_type: animal.productionType || "",
        vaccination_status: animal.vaccinationStatus || "",
        color_markings: animal.colorMarkings || "",
        dam_id: animal.damId || "",
        sire_id: animal.sireId || "",
        offspring_ids: animal.offspringIds || [],
        id_tag: animal.idTag || "",
        rfid_tag: animal.rfidTag || "",
        for_sale: false,
        price: animal.price ?? null,
        photo_urls: [],
        created_at: dateValue(animal.createdAt),
        updated_at: dateValue(animal.updatedAt),
        created_by: currentUser?.name || currentUser?.email || "You",
        created_by_email: currentUser?.email || "",
        ownership_history: []
    };
}

document.addEventListener('DOMContentLoaded', () => {
    document.getElementById('hr-type')?.addEventListener('change', toggleTreatmentFields);
});

async function loadLivestock() {
    if (!currentUser || currentUser.role === 'BUYER') return;

    try {
        const searchTerm = document.getElementById('search-input')?.value || '';
        const filter = document.getElementById('health-filter')?.value || '';
        const gender = document.getElementById('gender-filter')?.value || '';
        const species = document.getElementById('species-filter')?.value || '';
        const breed = document.getElementById('breed-filter')?.value || '';
        const status = document.getElementById('status-filter')?.value || '';

        const firebaseRepository = await getFirebaseAnimalRepository();
        if (firebaseRepository) {
            const all = await listFirebaseAnimals(firebaseRepository);
            const normalizedSearch = searchTerm.trim().toLowerCase();
            const filtered = all.filter(animal =>
                (!status || animalStatus(animal) === status.toUpperCase())
                && (!gender || (animal.gender || "").toLowerCase() === gender.toLowerCase())
                && (!species || (animal.species || "").toLowerCase() === species.toLowerCase())
                && (!breed || (animal.breed || "").toLowerCase().includes(breed.toLowerCase()))
                && (!filter || (animal.health_status || "").toLowerCase() === filter.toLowerCase())
                && (!normalizedSearch || [animal.id_tag, animal.species, animal.breed, animal.location, animal.gender]
                    .some(value => String(value || "").toLowerCase().includes(normalizedSearch)))
            );
            cachedAnimals = all;
            if (currentView === 'animals') {
                displayLivestock(filtered.slice(currentPage * pageSize, (currentPage + 1) * pageSize));
            }
            if (currentView === 'sales') renderSales();
            if (currentView === 'health') renderHealth();
            if (currentView === 'reports') renderReports();
            renderDashboard();
            return;
        }

        let url = `/api/livestock/?page=${currentPage}&limit=${pageSize}`;
        if (searchTerm) url += `&q=${encodeURIComponent(searchTerm)}`;
        if (filter) url += `&filter=${encodeURIComponent(filter)}`;
        if (gender) url += `&gender=${encodeURIComponent(gender)}`;
        if (species) url += `&species=${encodeURIComponent(species)}`;
        if (breed) url += `&breed=${encodeURIComponent(breed)}`;
        if (status) url += `&status=${encodeURIComponent(status)}`;

        const response = await fetch(url);
        if (!response.ok) {
            const error = await response.json();
            showAlert('Error loading records: ' + (error.error || 'Unknown error'), 'danger');
            return;
        }

        cachedAnimals = await response.json();
        if (currentView === 'animals') {
            displayLivestock(currentUser.role === 'ADMIN' ? cachedAnimals : cachedAnimals.filter(isOwnAnimal));
        }
        if (currentView === 'sales') renderSales();
        if (currentView === 'health') renderHealth();
        if (currentView === 'reports') renderReports();
        renderDashboard();
    } catch (error) {
        showAlert('Network error: ' + error.message, 'danger');
    }
}

function isOwnAnimal(animal) {
    if (!currentUser) return false;
    const ownerEmail = animal.created_by_email || '';
    if (ownerEmail && ownerEmail.toLowerCase() === currentUser.email.toLowerCase()) return true;
    const createdBy = (animal.created_by || '').toLowerCase();
    return createdBy === currentUser.email.toLowerCase()
        || (currentUser.name && createdBy === currentUser.name.toLowerCase());
}

function animalStatus(animal) {
    return (animal.status || 'ACTIVE').toUpperCase();
}

function statusBadgeHtml(animal) {
    const status = animalStatus(animal);
    if (status === 'SOLD') return '<span class="badge bg-info text-dark">Sold</span>';
    if (status === 'DEAD') return '<span class="badge bg-dark">Dead</span>';
    if (status === 'ARCHIVED') return '<span class="badge bg-secondary">Archived</span>';
    return '<span class="badge bg-success">Active</span>';
}

function canModifyAnimal(animal) {
    if (!currentUser || currentUser.role === 'BUYER') return false;
    if (currentUser.role === 'ADMIN') return true;
    return isOwnAnimal(animal);
}

function displayLivestock(animals) {
    const tableBody = document.getElementById('livestock-table-body');
    tableBody.innerHTML = '';

    if (animals.length === 0) {
        tableBody.innerHTML = '<tr><td colspan="12" class="text-center text-muted py-4">No records found. Add your first livestock!</td></tr>';
        return;
    }

    animals.forEach(animal => {
        const row = document.createElement('tr');
        const statusBadge = statusBadgeHtml(animal);
        const displayAge = calculateAgeFromDateOfBirth(animal.date_of_birth);
        const canModify = canModifyAnimal(animal);
        const createdAt = animal.created_at || animal.date;
        const isActive = animalStatus(animal) === 'ACTIVE';

        row.innerHTML = `
            <td data-label="ID Tag">${animal.id_tag || animal.id}</td>
            <td data-label="RFID">${animal.rfid_tag || '—'}</td>
            <td data-label="Species"><strong>${animal.species}</strong></td>
            <td data-label="Breed">${animal.breed}</td>
            <td data-label="Age">${displayAge !== null ? displayAge : (animal.age ?? 'N/A')}</td>
            <td data-label="Weight">${animal.weight} kg</td>
            <td data-label="Status">${statusBadge}</td>
            <td data-label="Gender">${animal.gender}</td>
            <td data-label="Type">${animal.classification}</td>
            <td data-label="Price">${formatPrice(animal.price)}</td>
            <td data-label="Owner">${animal.created_by || 'N/A'}</td>
            <td data-label="Created At">${createdAt ? new Date(createdAt).toLocaleDateString() : 'N/A'}</td>
            <td data-label="Actions" class="table-actions actions-cell">
                <button class="btn btn-sm btn-info action-btn" data-action="view" data-id="${animal.id}" title="View">
                    <i class="bi bi-eye"></i>
                </button>
                <button class="btn btn-sm btn-warning action-btn" data-action="edit" data-id="${animal.id}" title="Edit" ${canModify ? '' : 'disabled'}>
                    <i class="bi bi-pencil"></i>
                </button>
                <button class="btn btn-sm btn-dark action-btn" data-action="dead" data-id="${animal.id}" title="Mark as Dead" ${canModify && isActive ? '' : 'disabled'}>
                    <i class="bi bi-heartbreak"></i>
                </button>
                <button class="btn btn-sm btn-danger action-btn" data-action="delete" data-id="${animal.id}" title="Delete" ${canModify ? '' : 'disabled'}>
                    <i class="bi bi-trash"></i>
                </button>
            </td>
        `;
        tableBody.appendChild(row);
    });

    bindRowActions(tableBody, {
        view: viewDetails,
        edit: editAnimal,
        dead: markAnimalDead,
        delete: deleteAnimal
    });
}

/* ---------------- Sold / Dead (separated lists) ---------------- */

async function loadByStatus(status) {
    if (!currentUser || currentUser.role === 'BUYER') return [];
    try {
        const firebaseRepository = await getFirebaseAnimalRepository();
        if (firebaseRepository) return (await listFirebaseAnimals(firebaseRepository))
            .filter(animal => animalStatus(animal) === status.toUpperCase());
        const response = await fetch(`/api/livestock/?status=${status}&page=0&limit=${pageSize}`);
        if (!response.ok) return [];
        return await response.json();
    } catch (error) {
        return [];
    }
}

async function loadAllByStatus(status) {
    if (!currentUser || currentUser.role === 'BUYER') return [];
    const firebaseRepository = await getFirebaseAnimalRepository();
    if (firebaseRepository) return (await listFirebaseAnimals(firebaseRepository))
        .filter(animal => animalStatus(animal) === status.toUpperCase());
    const animals = [];
    for (let page = 0; ; page++) {
        const response = await fetch(`/api/livestock/?status=${encodeURIComponent(status)}&page=${page}&limit=${pageSize}`);
        if (!response.ok) throw new Error('Could not load all animal records');
        const currentPageAnimals = await response.json();
        animals.push(...currentPageAnimals);
        if (currentPageAnimals.length < pageSize) return animals;
    }
}

async function loadSoldAnimals() {
    cachedSoldAnimals = await loadByStatus('SOLD');
    renderStatusList('sold-table-body', visibleStatusAnimals(cachedSoldAnimals), true);
}

async function loadDeadAnimals() {
    cachedDeadAnimals = await loadByStatus('DEAD');
    renderStatusList('dead-table-body', visibleStatusAnimals(cachedDeadAnimals), false);
}

function visibleStatusAnimals(list) {
    if (!currentUser) return [];
    if (currentUser.role === 'ADMIN') return list;
    return list.filter(isOwnAnimal);
}

function renderStatusList(tbodyId, animals, showPrice) {
    const tableBody = document.getElementById(tbodyId);
    if (!tableBody) return;
    const colspan = showPrice ? 9 : 8;
    tableBody.innerHTML = '';
    if (animals.length === 0) {
        tableBody.innerHTML = `<tr><td colspan="${colspan}" class="text-center text-muted py-4">No animals in this list.</td></tr>`;
        return;
    }

    animals.forEach(animal => {
        const row = document.createElement('tr');
        const displayAge = calculateAgeFromDateOfBirth(animal.date_of_birth);
        const canModify = canModifyAnimal(animal);
        const isArchived = animalStatus(animal) === 'ARCHIVED';
        row.innerHTML = `
            <td data-label="ID Tag">${animal.id_tag || animal.id}</td>
            <td data-label="Species"><strong>${animal.species}</strong></td>
            <td data-label="Breed">${animal.breed}</td>
            <td data-label="Age">${displayAge !== null ? displayAge : (animal.age ?? 'N/A')}</td>
            <td data-label="Weight">${animal.weight} kg</td>
            <td data-label="Status">${statusBadgeHtml(animal)}</td>
            <td data-label="${showPrice ? 'Seller' : 'Owner'}">${animal.created_by || 'N/A'}</td>
            ${showPrice ? `<td data-label="Price">${formatPrice(animal.price)}</td>` : ''}
            <td data-label="Actions" class="table-actions actions-cell">
                <button class="btn btn-sm btn-info action-btn" data-action="view" data-id="${animal.id}" title="View">
                    <i class="bi bi-eye"></i>
                </button>
                <button class="btn btn-sm btn-warning action-btn" data-action="edit" data-id="${animal.id}" title="Edit" ${canModify ? '' : 'disabled'}>
                    <i class="bi bi-pencil"></i>
                </button>
                ${isArchived ? `<button class="btn btn-sm btn-success action-btn" data-action="restore" data-id="${animal.id}" title="Restore to active herd" ${canModify ? '' : 'disabled'}>
                    <i class="bi bi-arrow-counterclockwise"></i>
                </button>` : ''}
            </td>
        `;
        tableBody.appendChild(row);
    });

    bindRowActions(tableBody, { view: viewDetails, edit: editAnimal, restore: restoreAnimal });
}

async function restoreAnimal(id) {
    try {
        const firebaseRepository = await getFirebaseAnimalRepository();
        let animal;
        if (firebaseRepository) {
            const firebaseAnimal = await firebaseRepository.getMyAnimal(id);
            animal = {
                ...mapFirebaseAnimal(firebaseAnimal),
                photo_urls: (await Promise.all((firebaseAnimal.photoPaths || [])
                    .map(path => firebaseRepository.getAnimalPhotoUrl(path).catch(() => null)))).filter(Boolean)
            };
        } else {
            const animalResponse = await fetch(`/api/livestock/${encodeURIComponent(id)}`);
            if (!animalResponse.ok) throw new Error('Could not load the archived animal');
            animal = await animalResponse.json();
        }
        if (!canModifyAnimal(animal)) {
            showAlert('You can only restore your own records', 'warning');
            return;
        }
        if (animalStatus(animal) !== 'ARCHIVED') {
            showAlert('This animal is no longer archived. Refresh the list and try again.', 'warning');
            return;
        }
        if (!confirm(`Restore ${animal.species} (${animal.id_tag || id}) to the active herd?`)) return;

        if (firebaseRepository) {
            await firebaseRepository.updateMyAnimalStatus(id, "ACTIVE");
        } else {
            const response = await fetch(`/api/livestock/${encodeURIComponent(id)}/status`, {
                method: 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ status: 'ACTIVE' })
            });
            if (!response.ok) {
                const error = await response.json().catch(() => ({}));
                throw new Error(error.error || 'Could not restore animal');
            }
        }
        showAlert('Animal restored to the active herd.', 'success');
        await Promise.all([loadArchivedAnimals(), loadLivestock()]);
    } catch (error) {
        showAlert('Error restoring animal: ' + error.message, 'danger');
    }
}

async function editAnimal(id) {
    window.location.href = `/add-livestock.html?id=${encodeURIComponent(id)}`;
}

async function deleteAnimal(id) {
    const animal = cachedAnimals.find(a => String(a.id) === String(id));
    if (!animal) {
        showAlert('Animal not found', 'danger');
        return;
    }
    if (!canModifyAnimal(animal)) {
        showAlert('You can only delete your own records', 'warning');
        return;
    }
    if (!confirm('Are you sure you want to delete this record?')) return;

    try {
        const firebaseRepository = await getFirebaseAnimalRepository();
        if (firebaseRepository) {
            await firebaseRepository.deleteMyAnimal(id);
        } else {
            const response = await fetch(`/api/livestock/${id}`, { method: 'DELETE' });
            if (!response.ok) {
                const error = await response.json();
                throw new Error(error.error || 'Delete failed');
            }
        }
        showAlert('Record deleted successfully!', 'success');
        await loadLivestock();
    } catch (error) {
        showAlert('Error deleting record: ' + error.message, 'danger');
    }
}

async function markAnimalDead(id) {
    const animal = cachedAnimals.find(a => String(a.id) === String(id));
    if (!animal) {
        showAlert('Animal not found', 'danger');
        return;
    }
    if (!canModifyAnimal(animal)) {
        showAlert('You can only update your own records', 'warning');
        return;
    }
    if (!confirm(`Mark ${animal.species} (${animal.id_tag || id}) as dead? It will be moved to the Dead list.`)) return;

    try {
        const firebaseRepository = await getFirebaseAnimalRepository();
        if (firebaseRepository) {
            await firebaseRepository.updateMyAnimalStatus(id, "DEAD");
        } else {
            const response = await fetch(`/api/livestock/${id}/status`, {
                method: 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ status: 'DEAD' })
            });
            if (!response.ok) {
                const error = await response.json();
                throw new Error(error.error || 'Could not mark animal as dead');
            }
        }
        showAlert('Animal marked as dead.', 'success');
        await loadLivestock();
    } catch (error) {
        showAlert('Error updating status: ' + error.message, 'danger');
    }
}

async function viewDetails(id) {
    const animal = cachedAnimals.find(a => String(a.id) === String(id))
        || cachedSoldAnimals.find(a => String(a.id) === String(id))
        || cachedDeadAnimals.find(a => String(a.id) === String(id))
        || cachedMarketplace.find(a => String(a.id) === String(id));
    if (!animal) {
        showAlert('Animal not found', 'danger');
        return;
    }
    currentDetailAnimal = animal;

    document.getElementById('viewModalBody').innerHTML = `
        <div id="detail-photos"></div>
        <div class="row">
            <div class="col-md-6">
                <p><strong>Species:</strong> ${animal.species}</p>
                <p><strong>Breed:</strong> ${animal.breed}</p>
                <p><strong>Gender:</strong> ${animal.gender}</p>
                <p><strong>Classification:</strong> ${animal.classification}</p>
                <p><strong>Age:</strong> ${calculateAgeFromDateOfBirth(animal.date_of_birth) ?? animal.age} years</p>
                <p><strong>Weight:</strong> ${animal.weight} kg</p>
            </div>
            <div class="col-md-6">
                <p><strong>Status:</strong> ${statusBadgeHtml(animal)}</p>
                <p><strong>Health Status:</strong> <span class="badge ${animal.health_status === 'Healthy' ? 'bg-success' : 'bg-danger'}">${animal.health_status}</span></p>
                <p><strong>Vaccination:</strong> ${animal.vaccination_status || 'N/A'}</p>
                <p><strong>Production Type:</strong> ${animal.production_type || 'N/A'}</p>
                <p><strong>Location:</strong> ${animal.location || 'N/A'}</p>
                <p><strong>Colour / Markings:</strong> ${animal.color_markings || 'N/A'}</p>
                <p><strong>Dam (Mother) ID:</strong> ${animal.dam_id || 'N/A'}</p>
                <p><strong>Sire (Father) ID:</strong> ${animal.sire_id || 'N/A'}</p>
                <p><strong>Offspring IDs:</strong> ${(animal.offspring_ids || []).join(', ') || 'None linked'}</p>
                <p><strong>ID Tag:</strong> ${animal.id_tag || 'N/A'}</p>
                <p><strong>RFID Tag:</strong> ${animal.rfid_tag || 'N/A'}</p>
                <p><strong>RFID Tag:</strong> ${escapeProfileText(animal.rfid_tag || 'N/A')}</p>
                <p><strong>Price:</strong> ${formatPrice(animal.price)}</p>
                <p><strong>Seller:</strong> ${animal.created_by || 'N/A'}</p>
            </div>
        </div>
        <div id="detail-buy"></div>
        <hr>
        <p><strong>Date of Birth:</strong> ${animal.date_of_birth || 'N/A'}</p>
        <p><strong>Acquisition Date:</strong> ${animal.acquisition_date || 'N/A'}</p>
        <p><strong>Notes:</strong> ${animal.notes || 'None'}</p>
        <h6 class="mt-3">Ownership History</h6>
        <div class="list-group list-group-flush mb-3">
            ${(animal.ownership_history || []).slice().reverse().map(event => '<div class="list-group-item px-0"><small>' + (event.changed_at ? new Date(event.changed_at).toLocaleString() : 'Date unavailable') + ' · ' + (event.from_owner || 'Initial registration') + ' → ' + (event.to_owner || 'Unknown owner') + (event.reason ? ' · ' + event.reason : '') + '</small></div>').join('') || '<div class="text-muted small">No ownership history available.</div>'}
        </div>
        <p><strong>Created By:</strong> ${animal.created_by || 'N/A'}</p>
        <p><strong>Updated By:</strong> ${animal.updated_by || 'N/A'}</p>
        <p><small class="text-muted">Created: ${animal.created_at ? new Date(animal.created_at).toLocaleString() : 'N/A'} | Updated: ${animal.updated_at ? new Date(animal.updated_at).toLocaleString() : 'N/A'}</small></p>
        <hr>
        <div class="d-flex justify-content-between align-items-center mb-2">
            <h6 class="mb-0"><i class="bi bi-heart-pulse me-1"></i>Breeding & Reproduction</h6>
            <button class="btn btn-sm btn-outline-success" id="detail-add-breeding" style="display:none">
                <i class="bi bi-plus-lg"></i> Add breeding event
            </button>
        </div>
        <div id="detail-breeding-records" class="small text-muted">Loading breeding history…</div>
        <hr>
        <div class="d-flex justify-content-between align-items-center mb-2">
            <h6 class="mb-0"><i class="bi bi-clipboard2-pulse me-1"></i>Health Records</h6>
            <button class="btn btn-sm btn-outline-success" id="detail-add-health" style="display:none">
                <i class="bi bi-plus-lg"></i> Add Health Record
            </button>
        </div>
        <div id="detail-health-records" class="small text-muted">Loading health records…</div>
        <hr>
        <div class="d-flex justify-content-between align-items-center mb-2">
            <h6 class="mb-0"><i class="bi bi-cash-coin me-1"></i>Financial performance</h6>
            <div class="d-flex gap-2">
                <button class="btn btn-sm btn-outline-success" id="detail-add-valuation" style="display:none">Record valuation</button>
                <button class="btn btn-sm btn-outline-primary" id="detail-export-financials" style="display:none">Export financial report</button>
            </div>
        </div>
        <div id="detail-financial-summary" class="small text-muted">Loading financial summary…</div>
    `;

    renderDetailPhotos(animal);

    const buyContainer = document.getElementById('detail-buy');
    if (currentUser.role === 'BUYER' && animal.for_sale !== false && !animal.pending_request) {
        const buyBtn = document.createElement('button');
        buyBtn.className = 'btn btn-success w-100 mb-2';
        buyBtn.innerHTML = '<i class="bi bi-bag-check"></i> Request to Buy';
        buyBtn.addEventListener('click', () => {
            bootstrap.Modal.getInstance(document.getElementById('viewModal'))?.hide();
            openBuyModal(animal.id);
        });
        buyContainer.appendChild(buyBtn);
    }

    const addHealthBtn = document.getElementById('detail-add-health');
    if (canModifyAnimal(animal)) {
        addHealthBtn.style.display = 'inline-block';
        addHealthBtn.addEventListener('click', () => openHealthRecordModal(animal.id));
    }

    // Let the user jump straight from viewing an animal to editing it
    const editBtn = document.getElementById('view-edit-btn');
    if (editBtn) {
        const canModify = canModifyAnimal(animal);
        editBtn.style.display = canModify ? '' : 'none';
        editBtn.onclick = () => {
            bootstrap.Modal.getInstance(document.getElementById('viewModal'))?.hide();
            editAnimal(animal.id);
        };
    }
    const weightBtn = document.getElementById('view-weight-btn');
    if (weightBtn) {
        weightBtn.style.display = canModifyAnimal(animal) ? '' : 'none';
    }

    // Allow marking a live animal as dead straight from the details view
    const deadBtn = document.getElementById('view-dead-btn');
    if (deadBtn) {
        const canMark = canModifyAnimal(animal) && animalStatus(animal) === 'ACTIVE';
        deadBtn.style.display = canMark ? '' : 'none';
        deadBtn.onclick = () => {
            bootstrap.Modal.getInstance(document.getElementById('viewModal'))?.hide();
            markAnimalDead(animal.id);
        };
    }

    const addBreedingBtn = document.getElementById('detail-add-breeding');
    if (canModifyAnimal(animal) && String(animal.gender || '').toUpperCase() === 'FEMALE') {
        addBreedingBtn.style.display = 'inline-block';
        addBreedingBtn.addEventListener('click', () => openBreedingRecordModal(animal));
    }

    new bootstrap.Modal(document.getElementById('viewModal')).show();
    loadHealthRecordsIntoDetail(animal);
    loadBreedingRecordsIntoDetail(animal);
    const financialContainer = document.getElementById('detail-financial-summary');
    const addValuationButton = document.getElementById('detail-add-valuation');
    const exportFinancialButton = document.getElementById('detail-export-financials');
    if (canModifyAnimal(animal)) {
        addValuationButton.style.display = 'inline-block';
        exportFinancialButton.style.display = 'inline-block';
        addValuationButton.addEventListener('click', () => openAnimalValuationModal(animal));
        exportFinancialButton.addEventListener('click', () => exportAnimalFinancialReport(animal));
        loadAnimalFinancialSummary(animal);
    } else if (financialContainer) {
        financialContainer.textContent = 'Financial details are available to the owning farm and administrators.';
    }
}

function renderDetailPhotos(animal) {
    const container = document.getElementById('detail-photos');
    const photoUrls = Array.isArray(animal.photo_urls) ? animal.photo_urls : [];
    if (photoUrls.length === 0) return;

    const main = document.createElement('img');
    main.className = 'detail-photo mb-2';
    main.alt = `${animal.species} photo`;
    main.src = photoUrls[0];
    container.appendChild(main);

    if (photoUrls.length > 1) {
        const thumbs = document.createElement('div');
        thumbs.className = 'd-flex gap-2 mb-3 flex-wrap';
        photoUrls.forEach((url, index) => {
            const thumb = document.createElement('img');
            thumb.className = 'detail-photo-thumb' + (index === 0 ? ' active' : '');
            thumb.alt = `Photo ${index + 1}`;
            thumb.src = url;
            thumb.addEventListener('click', () => {
                main.src = url;
                thumbs.querySelectorAll('.detail-photo-thumb').forEach(t => t.classList.remove('active'));
                thumb.classList.add('active');
            });
            thumbs.appendChild(thumb);
        });
        container.appendChild(thumbs);
    }
}

async function loadHealthRecordsIntoDetail(animal) {
    const container = document.getElementById('detail-health-records');
    if (!container) return;
    if (currentUser && currentUser.role === 'BUYER') {
        container.textContent = 'Health records are available to farm users only.';
        return;
    }
    try {
        let records;
        if (animal.firebaseOwned) {
            const firebaseAccess = await getFirebaseAnimalRepository();
            if (!firebaseAccess) throw new Error("Firebase identity is unavailable.");
            const healthRepository = await import("./firebase-health-repository.js");
            records = await healthRepository.listMyHealthRecords(animal.id);
        } else {
            const response = await fetch(`/api/livestock/${encodeURIComponent(animal.id)}/health-records`);
            if (!response.ok) {
                container.textContent = 'Health records are unavailable right now.';
                return;
            }
            records = await response.json();
        }
        container.innerHTML = '';
        if (records.length === 0) {
            container.textContent = 'No health records recorded yet.';
            return;
        }
        records.forEach(record => {
            const item = document.createElement('div');
            item.className = 'border rounded p-2 mb-2';
            const head = document.createElement('div');
            head.className = 'd-flex justify-content-between align-items-center';
            const title = document.createElement('span');
            title.className = 'fw-semibold';
            title.textContent = `${record.type} - ${record.record_date || 'date unknown'}`;
            head.appendChild(title);
            if (canModifyAnimal(animal)) {
                const actions = document.createElement('div');
                actions.className = 'd-flex gap-2';
                const edit = document.createElement('button');
                edit.className = 'btn btn-sm btn-outline-primary';
                edit.textContent = 'Edit';
                if (!(animal.firebaseOwned && record.medication_id)) {
                    edit.addEventListener('click', () => editHealthRecord(animal.id, record));
                    actions.appendChild(edit);
                }
                const history = document.createElement('button');
                history.className = 'btn btn-sm btn-outline-secondary';
                history.textContent = 'History';
                history.addEventListener('click', () => viewHealthRecordHistory(animal.id, record.id));
                actions.appendChild(history);
                const del = document.createElement('button');
                del.className = 'btn btn-sm btn-outline-danger';
                del.innerHTML = '<i class="bi bi-trash"></i>';
                del.title = 'Delete record';
                del.addEventListener('click', () => deleteHealthRecord(animal.id, record.id, !!(animal.firebaseOwned && record.medication_id)));
                actions.appendChild(del);
                head.appendChild(actions);
            }
            item.appendChild(head);
            const meta = document.createElement('div');
            meta.className = 'text-muted';
            const parts = [];
            if (record.vet) parts.push(`Vet: ${record.vet}`);
            if (record.medication_name) parts.push(`Medication: ${record.medication_name}`);
            if (record.medication_batch) parts.push(`Batch: ${record.medication_batch}`);
            if (record.quantity_used != null) parts.push(`Used: ${record.quantity_used} ${record.quantity_unit || ''}`.trim());
            if (record.next_due_date) parts.push(`Next due: ${record.next_due_date}`);
            if (animal.firebaseOwned && record.meat_withdrawal_days > 0) parts.push(`Meat withdrawal: ${record.meat_withdrawal_days} days`);
            if (animal.firebaseOwned && record.milk_withdrawal_days > 0) parts.push(`Milk withdrawal: ${record.milk_withdrawal_days} days`);
            meta.textContent = parts.join(' · ') || ' ';
            item.appendChild(meta);
            if (animal.firebaseOwned && ((record.meat_withdrawal_days || 0) > 0 || (record.milk_withdrawal_days || 0) > 0)) {
                const warning = document.createElement('div');
                warning.className = 'alert alert-warning py-2 mt-2 mb-0';
                warning.textContent = 'Withdrawal periods are recorded, but Firebase release dates are not calculated yet. Follow the veterinarian and product label before sale or consumption.';
                item.appendChild(warning);
            }
            if (record.meat_withdrawal_active || record.milk_withdrawal_active) {
                const warning = document.createElement('div');
                warning.className = 'alert alert-warning py-2 mt-2 mb-0';
                const messages = [];
                if (record.meat_withdrawal_active) messages.push(`Meat withdrawal active until ${record.meat_release_date}`);
                if (record.milk_withdrawal_active) messages.push(`Milk withdrawal active until ${record.milk_release_date}`);
                warning.textContent = messages.join(' · ') + '. Do not sell or consume affected products before release.';
                item.appendChild(warning);
            }
            if (record.notes) {
                const notes = document.createElement('div');
                notes.textContent = record.notes;
                item.appendChild(notes);
            }
            container.appendChild(item);
        });
    } catch (error) {
        container.textContent = 'Could not load health records.';
    }
}

function openHealthRecordModal(livestockId) {
    pendingHealthRecordAnimalId = livestockId;
    const animal = currentDetailAnimal || {};
    document.getElementById('health-record-animal').textContent =
        `${animal.species || ''} ${animal.breed || ''} (${animal.id_tag || livestockId})`.trim();
    document.getElementById('hr-record-id').value = '';
    document.getElementById('healthRecordModal').querySelector('.modal-title').textContent = 'Add Health Record';
    document.getElementById('save-health-record-btn').innerHTML = '<i class="bi bi-clipboard2-pulse"></i> Save Record';
    document.getElementById('hr-type').value = 'Vaccination';
    document.getElementById('hr-medication-id').value = '';
    document.getElementById('hr-medication-name').value = '';
    document.getElementById('hr-quantity-used').value = '';
    document.getElementById('hr-meat-withdrawal').value = '0';
    document.getElementById('hr-milk-withdrawal').value = '0';
    toggleTreatmentFields();
    configureFirebaseTreatmentFields(!!animal.firebaseOwned);
    loadMedicationOptions();
    document.getElementById('hr-date').value = new Date().toISOString().slice(0, 10);
    document.getElementById('hr-next-due').value = '';
    document.getElementById('hr-vet').value = '';
    document.getElementById('hr-notes').value = '';
    new bootstrap.Modal(document.getElementById('healthRecordModal')).show();
}

async function loadMedicationOptions() {
    const select = document.getElementById('hr-medication-id');
    if (!select) return;
    try {
        let items;
        if (currentDetailAnimal?.firebaseOwned) {
            const medicationRepository = await import("./firebase-medication-repository.js");
            items = await medicationRepository.listMyMedicationStocks();
        } else {
            const response = await fetch('/api/medications');
            items = await response.json().catch(() => []);
            if (!response.ok) throw new Error('Could not load medication stock');
        }
        select.innerHTML = '<option value="">No stock item selected</option>';
        items.forEach(item => {
            const option = document.createElement('option');
            option.value = item.id;
            option.textContent = `${item.product_name} · ${item.batch_number} · ${item.quantity} ${item.unit}${item.is_expired ? ' · EXPIRED' : ''}`;
            option.disabled = item.is_expired || item.quantity <= 0;
            select.appendChild(option);
        });
    } catch (error) {
        showAlert(error.message, 'warning');
    }
}

function toggleTreatmentFields() {
    const type = document.getElementById('hr-type')?.value;
    const visible = ['Treatment', 'Deworming'].includes(type);
    const panel = document.getElementById('hr-treatment-fields');
    if (panel) panel.style.display = visible ? 'block' : 'none';
}

function configureFirebaseTreatmentFields(firebaseOwned, stockLinked = false) {
    const stockLabel = document.querySelector('label[for="hr-medication-id"]');
    const stockSelect = document.getElementById('hr-medication-id');
    const quantityInput = document.getElementById('hr-quantity-used');
    if (stockLabel) stockLabel.hidden = false;
    if (stockSelect) {
        stockSelect.hidden = false;
        stockSelect.disabled = stockLinked;
        stockSelect.onchange = null;
    }
    if (quantityInput?.parentElement) quantityInput.parentElement.hidden = false;
    if (quantityInput) {
        quantityInput.disabled = stockLinked || (firebaseOwned && !stockSelect?.value);
        quantityInput.readOnly = stockLinked;
    }
    const guidance = document.querySelector('#hr-treatment-fields .form-text');
    if (guidance) guidance.textContent = firebaseOwned
        ? 'Select a medication batch to deduct stock atomically. Withdrawal release dates are calculated by the trusted backend. Follow veterinary and product-label guidance.'
        : 'Enter the exact withdrawal periods from the product label or veterinarian. The system calculates release dates; it does not prescribe treatment.';
    if (stockSelect && firebaseOwned) {
        stockSelect.onchange = () => {
            if (quantityInput) quantityInput.disabled = stockLinked || !stockSelect.value;
        };
    }
}

function editHealthRecord(livestockId, record) {
    pendingHealthRecordAnimalId = livestockId;
    document.getElementById('hr-record-id').value = record.id;
    document.getElementById('health-record-animal').textContent = 'Edit health record';
    document.getElementById('healthRecordModal').querySelector('.modal-title').textContent = 'Edit Health Record';
    document.getElementById('hr-type').value = record.type || 'Checkup';
    document.getElementById('hr-date').value = record.record_date || '';
    document.getElementById('hr-next-due').value = record.next_due_date || '';
    document.getElementById('hr-vet').value = record.vet || '';
    document.getElementById('hr-notes').value = record.notes || '';
    document.getElementById('hr-medication-id').value = currentDetailAnimal?.firebaseOwned ? '' : (record.medication_id || '');
    document.getElementById('hr-medication-name').value = record.medication_name || '';
    document.getElementById('hr-quantity-used').value = currentDetailAnimal?.firebaseOwned ? '' : (record.quantity_used ?? '');
    document.getElementById('hr-meat-withdrawal').value = record.meat_withdrawal_days ?? 0;
    document.getElementById('hr-milk-withdrawal').value = record.milk_withdrawal_days ?? 0;
    toggleTreatmentFields();
    const firebaseOwned = !!currentDetailAnimal?.firebaseOwned;
    const stockLinked = firebaseOwned && !!record.medication_id;
    configureFirebaseTreatmentFields(firebaseOwned, stockLinked);
    loadMedicationOptions().then(() => {
        document.getElementById('hr-medication-id').value = record.medication_id || '';
        configureFirebaseTreatmentFields(firebaseOwned, stockLinked);
    });
    document.getElementById('save-health-record-btn').innerHTML = '<i class="bi bi-check2-circle"></i> Update Record';
    new bootstrap.Modal(document.getElementById('healthRecordModal')).show();
}

async function viewHealthRecordHistory(livestockId, recordId) {
    try {
        let history;
        if (currentDetailAnimal?.firebaseOwned && String(currentDetailAnimal.id) === String(livestockId)) {
            const healthRepository = await import("./firebase-health-repository.js");
            history = await healthRepository.listMyHealthRecordAudit(livestockId, recordId);
        } else {
            const response = await fetch(`/api/livestock/${encodeURIComponent(livestockId)}/health-records/${encodeURIComponent(recordId)}/history`);
            history = await response.json().catch(() => []);
            if (!response.ok) throw new Error(history.error || 'Could not load health record history');
        }
        const lines = history.map(item => {
            const before = item.before ? JSON.stringify(item.before) : "—";
            const after = item.after ? JSON.stringify(item.after) : "—";
            return `${item.action} · ${item.changed_at || ''} · ${item.changed_by_email || item.actor_uid || ''}\\nBefore: ${before}\\nAfter: ${after}`;
        });
        window.alert(lines.join('\\n\\n') || 'No audit history available yet.');
    } catch (error) {
        showAlert(error.message, 'danger');
    }
}

async function saveHealthRecord() {
    if (!pendingHealthRecordAnimalId) return;
    const btn = document.getElementById('save-health-record-btn');
    btn.disabled = true;
    try {
        const body = {
            type: document.getElementById('hr-type').value,
            record_date: document.getElementById('hr-date').value,
            vet: document.getElementById('hr-vet').value,
            notes: document.getElementById('hr-notes').value,
            next_due_date: document.getElementById('hr-next-due').value || null,
            medication_id: document.getElementById('hr-medication-id').value || null,
            medication_name: document.getElementById('hr-medication-name').value.trim() || null,
            quantity_used: document.getElementById('hr-quantity-used').value ? Number(document.getElementById('hr-quantity-used').value) : null,
            meat_withdrawal_days: Number(document.getElementById('hr-meat-withdrawal').value || 0),
            milk_withdrawal_days: Number(document.getElementById('hr-milk-withdrawal').value || 0)
        };
        const recordId = document.getElementById('hr-record-id').value;
        if (currentDetailAnimal?.firebaseOwned && String(currentDetailAnimal.id) === String(pendingHealthRecordAnimalId)) {
            const healthRepository = await import("./firebase-health-repository.js");
            await healthRepository.saveMyHealthRecord(pendingHealthRecordAnimalId, recordId || null, {
                ...body
            });
        } else {
            const response = await fetch(
                `/api/livestock/${encodeURIComponent(pendingHealthRecordAnimalId)}/health-records${recordId ? '/' + encodeURIComponent(recordId) : ''}`, {
                    method: recordId ? 'PUT' : 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify(body)
                });
            const result = await response.json().catch(() => ({}));
            if (!response.ok) {
                throw new Error(result.error || 'Could not save the health record');
            }
        }
        bootstrap.Modal.getInstance(document.getElementById('healthRecordModal'))?.hide();
        document.getElementById('hr-record-id').value = '';
        showAlert(recordId ? 'Health record updated' : 'Health record saved', 'success');
        if (currentDetailAnimal) {
            loadHealthRecordsIntoDetail(currentDetailAnimal);
            // A vaccination marks the animal as vaccinated on the server
            if (body.type === 'Vaccination') {
                currentDetailAnimal.vaccination_status = 'Vaccinated';
            }
        }
        if (!currentDetailAnimal?.firebaseOwned) loadVaccinationReminders();
    } catch (error) {
        showAlert(error.message, 'danger');
    } finally {
        btn.disabled = false;
    }
}

async function deleteHealthRecord(livestockId, recordId, reversesStock = false) {
    let reversalReason = null;
    if (reversesStock) {
        reversalReason = window.prompt("This will restore the medication quantity to stock. Enter the reason for reversing this treatment record:");
        if (!reversalReason || !reversalReason.trim()) return;
    } else if (!window.confirm('Delete this health record?')) {
        return;
    }
    try {
        if (currentDetailAnimal?.firebaseOwned && String(currentDetailAnimal.id) === String(livestockId)) {
            const healthRepository = await import("./firebase-health-repository.js");
            await healthRepository.deleteMyHealthRecord(livestockId, recordId, reversalReason?.trim() || null);
        } else {
            const response = await fetch(
                `/api/livestock/${encodeURIComponent(livestockId)}/health-records/${encodeURIComponent(recordId)}`,
                { method: 'DELETE' });
            const result = await response.json().catch(() => ({}));
            if (!response.ok) {
                throw new Error(result.error || 'Could not delete the health record');
            }
        }
        showAlert('Health record deleted', 'success');
        if (currentDetailAnimal) loadHealthRecordsIntoDetail(currentDetailAnimal);
        if (!currentDetailAnimal?.firebaseOwned) loadVaccinationReminders();
    } catch (error) {
        showAlert(error.message, 'danger');
    }
}

/* ---------------- In-app notifications ---------------- */


async function loadArchivedAnimals() {
    const body = document.getElementById('archived-table-body');
    if (!body) return;
    body.innerHTML = '<tr><td colspan="8" class="text-center text-muted py-4">Loading archived animals…</td></tr>';
    try {
        const firebaseRepository = await getFirebaseAnimalRepository();
        if (firebaseRepository) {
            const animals = (await listFirebaseAnimals(firebaseRepository))
                .filter(animal => animalStatus(animal) === "ARCHIVED");
            renderStatusList('archived-table-body', animals, false);
            return;
        }
        const response = await fetch('/api/livestock/?status=ARCHIVED&page=0&limit=100');
        if (!response.ok) throw new Error('Could not load archived animals');
        const animals = await response.json();
        renderStatusList('archived-table-body',
            currentUser && currentUser.role === 'ADMIN' ? animals : animals.filter(isOwnAnimal),
            false);
    } catch (error) {
        body.innerHTML = '<tr><td colspan="8" class="text-center text-danger py-4">Could not load archived animals.</td></tr>';
        showAlert(error.message, 'danger');
    }
}


let pendingBreedingAnimal = null;

async function loadBreedingRecordsIntoDetail(animal) {
    const container = document.getElementById('detail-breeding-records');
    if (!container) return;
    if (!currentUser || currentUser.role === 'BUYER') {
        container.textContent = 'Breeding records are available to farm users only.';
        return;
    }
    try {
        let records;
        if (animal.firebaseOwned) {
            const repository = await import("./firebase-breeding-repository.js");
            records = await repository.listMyBreedingRecords(animal.id);
        } else {
            const response = await fetch(`/api/livestock/${encodeURIComponent(animal.id)}/breeding-records`);
            if (!response.ok) throw new Error('Breeding records unavailable');
            records = await response.json();
        }
        container.innerHTML = '';
        if (!records.length) {
            container.textContent = 'No breeding events recorded yet.';
            return;
        }
        records.forEach(record => {
            const item = document.createElement('div');
            item.className = 'border rounded p-2 mb-2';
            const title = document.createElement('div');
            title.className = 'fw-semibold';
            title.textContent = `${record.event_type.replaceAll('_', ' ')} · ${record.event_date}`;
            item.appendChild(title);
            const detail = document.createElement('div');
            detail.className = 'text-muted';
            const parts = [];
            if (record.sire_id) parts.push(`Sire: ${record.sire_id}`);
            if (record.expected_birth_date) parts.push(`Expected birth: ${record.expected_birth_date}`);
            if (record.outcome) parts.push(`Outcome: ${record.outcome}`);
            if (record.offspring_ids?.length) parts.push(`Offspring: ${record.offspring_ids.join(', ')}`);
            detail.textContent = parts.join(' · ');
            item.appendChild(detail);
            if (record.notes) {
                const notes = document.createElement('div');
                notes.textContent = record.notes;
                item.appendChild(notes);
            }
            if (canModifyAnimal(animal)) {
                const del = document.createElement('button');
                del.className = 'btn btn-sm btn-outline-danger mt-2';
                del.textContent = 'Delete event';
                del.addEventListener('click', () => deleteBreedingRecord(animal, record.id));
                item.appendChild(del);
            }
            container.appendChild(item);
        });
    } catch (error) {
        container.textContent = 'Could not load breeding history.';
    }
}

function ensureBreedingRecordModal() {
    if (document.getElementById('breedingRecordModal')) return;
    const modal = document.createElement('div');
    modal.className = 'modal fade';
    modal.id = 'breedingRecordModal';
    modal.tabIndex = -1;
    modal.innerHTML = `
        <div class="modal-dialog modal-dialog-centered modal-lg"><div class="modal-content">
            <div class="modal-header"><h5 class="modal-title">Record breeding event</h5><button type="button" class="btn-close" data-bs-dismiss="modal"></button></div>
            <div class="modal-body">
                <div class="mb-3"><label class="form-label" for="br-type">Event type</label>
                    <select id="br-type" class="form-select">
                        <option value="HEAT">Heat observation</option><option value="MATING">Mating</option>
                        <option value="PREGNANCY_CONFIRMATION">Pregnancy confirmation</option>
                        <option value="PREGNANCY_OUTCOME">Pregnancy outcome</option><option value="BIRTH">Birth</option>
                    </select>
                </div>
                <div class="mb-3"><label class="form-label" for="br-date">Event date</label><input id="br-date" type="date" class="form-control"></div>
                <div class="mb-3" id="br-sire-wrap"><label class="form-label" for="br-sire">Sire animal ID *</label><input id="br-sire" class="form-control" placeholder="Registered male animal ID"></div>
                <div class="mb-3" id="br-expected-wrap"><label class="form-label" for="br-expected">Expected birth date</label><input id="br-expected" type="date" class="form-control"></div>
                <div class="mb-3" id="br-outcome-wrap"><label class="form-label" for="br-outcome">Outcome</label>
                    <select id="br-outcome" class="form-select"><option value="PREGNANT">Pregnant</option><option value="ABORTED">Aborted</option><option value="STILLBORN">Stillborn</option><option value="COMPLICATION">Complication</option><option value="OTHER">Other</option></select>
                </div>
                <div class="mb-3" id="br-offspring-wrap"><label class="form-label" for="br-offspring">Registered offspring IDs (comma-separated)</label><input id="br-offspring" class="form-control" placeholder="Animal IDs, one or more"></div>
                <div class="mb-3"><label class="form-label" for="br-notes">Notes</label><textarea id="br-notes" class="form-control" rows="3"></textarea></div>
                <div class="form-text">For a birth, register each offspring as an animal first, then link its ID here. Parent links are validated against your herd.</div>
            </div>
            <div class="modal-footer"><button class="btn btn-outline-secondary" data-bs-dismiss="modal">Cancel</button><button id="br-save" class="btn btn-success">Save event</button></div>
        </div></div>`;
    document.body.appendChild(modal);
    document.getElementById('br-type').addEventListener('change', updateBreedingFormFields);
    document.getElementById('br-save').addEventListener('click', saveBreedingRecord);
}

function updateBreedingFormFields() {
    const type = document.getElementById('br-type').value;
    document.getElementById('br-expected-wrap').style.display = type === 'PREGNANCY_CONFIRMATION' ? '' : 'none';
    document.getElementById('br-outcome-wrap').style.display = type === 'PREGNANCY_OUTCOME' ? '' : 'none';
    document.getElementById('br-offspring-wrap').style.display = type === 'BIRTH' ? '' : 'none';
    document.getElementById('br-sire-wrap').style.display = ['MATING', 'PREGNANCY_CONFIRMATION', 'BIRTH'].includes(type) ? '' : 'none';
}

function openBreedingRecordModal(animal) {
    pendingBreedingAnimal = animal;
    ensureBreedingRecordModal();
    document.getElementById('br-type').value = 'HEAT';
    document.getElementById('br-date').value = new Date().toISOString().slice(0, 10);
    document.getElementById('br-sire').value = '';
    document.getElementById('br-expected').value = '';
    document.getElementById('br-outcome').value = 'PREGNANT';
    document.getElementById('br-offspring').value = '';
    document.getElementById('br-notes').value = '';
    updateBreedingFormFields();
    new bootstrap.Modal(document.getElementById('breedingRecordModal')).show();
}

async function saveBreedingRecord() {
    if (!pendingBreedingAnimal) return;
    const button = document.getElementById('br-save');
    button.disabled = true;
    try {
        const type = document.getElementById('br-type').value;
        if (type === 'MATING' && !document.getElementById('br-sire').value.trim()) {
            throw new Error('Select a sire animal when recording a mating event');
        }
        const body = {
            event_type: type,
            event_date: document.getElementById('br-date').value,
            sire_id: ['MATING', 'PREGNANCY_CONFIRMATION', 'BIRTH'].includes(type)
                ? (document.getElementById('br-sire').value.trim() || null) : null,
            expected_birth_date: type === 'PREGNANCY_CONFIRMATION' ? document.getElementById('br-expected').value || null : null,
            outcome: type === 'PREGNANCY_OUTCOME' ? document.getElementById('br-outcome').value : null,
            offspring_ids: type === 'BIRTH' ? document.getElementById('br-offspring').value.split(',').map(x => x.trim()).filter(Boolean) : [],
            notes: document.getElementById('br-notes').value.trim() || null
        };
        if (pendingBreedingAnimal.firebaseOwned) {
            const repository = await import("./firebase-breeding-repository.js");
            await repository.createMyBreedingRecord(pendingBreedingAnimal.id, body);
        } else {
            const response = await fetch(`/api/livestock/${encodeURIComponent(pendingBreedingAnimal.id)}/breeding-records`, {
                method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body)
            });
            const result = await response.json().catch(() => ({}));
            if (!response.ok) throw new Error(result.error || 'Could not save breeding event');
        }
        bootstrap.Modal.getInstance(document.getElementById('breedingRecordModal'))?.hide();
        showAlert('Breeding event saved.', 'success');
        loadBreedingRecordsIntoDetail(pendingBreedingAnimal);
        loadBreedingReminders();
    } catch (error) {
        showAlert(error.message, 'danger');
    } finally {
        button.disabled = false;
    }
}

async function deleteBreedingRecord(animal, recordId) {
    if (!confirm('Delete this breeding event? This will not remove parent links from offspring.')) return;
    try {
        if (animal.firebaseOwned) {
            const repository = await import("./firebase-breeding-repository.js");
            await repository.deleteMyBreedingRecord(animal.id, recordId);
        } else {
            const response = await fetch(`/api/livestock/${encodeURIComponent(animal.id)}/breeding-records/${encodeURIComponent(recordId)}`, { method: 'DELETE' });
            const result = await response.json().catch(() => ({}));
            if (!response.ok) throw new Error(result.error || 'Could not delete breeding event');
        }
        showAlert('Breeding event deleted.', 'success');
        loadBreedingRecordsIntoDetail(animal);
        loadBreedingReminders();
    } catch (error) {
        showAlert(error.message, 'danger');
    }
}
