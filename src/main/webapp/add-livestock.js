// Add Livestock page logic

const breedsBySpecies = {
    'Cattle': [
        'Holstein', 'Angus', 'Brahman', 'Jersey', 'Simmental', 'Hereford',
        'Nguni', 'Bonsmara', 'Afrikaner', 'Charolais', 'Limousin', 'Sahiwal',
        'Guernsey', 'Ayrshire', 'Santa Gertrudis', 'Beefmaster', 'Drakensberger'
    ],
    'Sheep': [
        'Merino', 'Dorper', 'Romney', 'Suffolk', 'Corriedale', 'Texel',
        'Dohne Merino', 'Damara', 'Hampshire', 'Dorset', 'Karakul',
        'Blackhead Persian', 'South African Mutton Merino', 'Ile de France', 'Van Rooy'
    ]
};

const classificationBySpeciesAndGender = {
    'Cattle': {
        'Male': ['Calf', 'Bull', 'Steer', 'Yearling'],
        'Female': ['Calf', 'Heifer', 'Cow', 'Yearling']
    },
    'Sheep': {
        'Male': ['Lamb', 'Ram', 'Wether', 'Yearling'],
        'Female': ['Lamb', 'Ewe', 'Yearling']
    }
};

let currentUser = null;
let googleClientId = null;
let originalIdTag = null;
const MAX_PHOTOS = 5;
const MAX_PHOTO_BYTES = 5 * 1024 * 1024;
let selectedPhotos = [];
let existingPhotoUrls = [];
let firebasePhotoPaths = [];
let firebaseAnimalRepository = null;
let firebaseAuthUser = null;

async function initializeFirebaseAnimalAccess() {
    try {
        const [{ auth }, { onAuthStateChanged }, repository] = await Promise.all([
            import("./firebase-auth.js"),
            import("https://www.gstatic.com/firebasejs/12.6.0/firebase-auth.js"),
            import("./firebase-animal-repository.js")
        ]);
        const user = await new Promise(resolve => {
            let unsubscribe = () => {};
            unsubscribe = onAuthStateChanged(auth, value => {
                unsubscribe();
                resolve(value);
            }, () => resolve(null));
        });
        if (!user || !currentUser?.email || !user.email
            || user.email.trim().toLowerCase() !== currentUser.email.trim().toLowerCase()
            || currentUser.role === "ADMIN" || currentUser.role === "BUYER") {
            return false;
        }
        firebaseAuthUser = user;
        firebaseAnimalRepository = repository;
        return true;
    } catch (error) {
        // A missing Firebase runtime config keeps the legacy session workflow available.
        console.info("Firebase animal access is not active on this deployment:", error.message);
        return false;
    }
}

function toLegacyAnimalShape(animal) {
    return {
        ...animal,
        id: animal.id,
        health_status: animal.healthStatus || "",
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
        for_sale: animal.forSale !== false,
        photo_urls: []
    };
}

document.addEventListener('DOMContentLoaded', async function() {
    setupEventListeners();
    await initializeAuth();
    await loadAnimalForEdit();
});

function setupEventListeners() {
    const form = document.getElementById('livestock-form');
    const speciesSelect = document.getElementById('species');
    const genderSelect = document.getElementById('gender');
    const dobInput = document.getElementById('date-of-birth');
    const cancelBtn = document.getElementById('cancel-btn');

    form.addEventListener('submit', handleFormSubmit);
    speciesSelect.addEventListener('change', updateBreedAndClassification);
    genderSelect.addEventListener('change', updateBreedAndClassification);
    if (dobInput) {
        dobInput.addEventListener('change', () => syncAgeWithDob(false));
    }
    const photoInput = document.getElementById('photos');
    if (photoInput) {
        photoInput.addEventListener('change', handlePhotoSelection);
    }
    if (cancelBtn) {
        cancelBtn.addEventListener('click', function (e) {
            e.preventDefault();
            closePage();
        });
    }
}

async function initializeAuth() {
    try {
        const [configResponse, sessionResponse] = await Promise.all([
            fetch('/api/auth/config'),
            fetch('/api/auth/session')
        ]);

        if (configResponse.ok) {
            const config = await configResponse.json();
            googleClientId = config.googleClientId;
        }

    if (sessionResponse.ok) {
            currentUser = await sessionResponse.json();
            await initializeFirebaseAnimalAccess();
            if (currentUser.role === 'BUYER') {
                // Buyers have no access to this page - send them to the marketplace
                window.location.replace('/index.html');
                return;
            }
            applyAuthState();
            if (currentUser.role === 'ADMIN') {
                await loadSellers();
            }
            document.body.classList.add('auth-ready');
            document.querySelector('.page-content')?.removeAttribute('aria-hidden');
            return;
        }

        window.location.replace('/signin.html');
    } catch (error) {
        console.error('Auth initialization error:', error);
        window.location.replace('/signin.html');
    }
}

function applyAuthState() {
    const formHint = document.getElementById('form-user-hint');
    const submitBtn = document.getElementById('submit-btn');
    const assignGroup = document.getElementById('assign-seller-group');

    if (assignGroup) {
        assignGroup.style.display = currentUser && currentUser.role === 'ADMIN' ? 'block' : 'none';
    }

    if (currentUser) {
        const name = (currentUser.name && currentUser.name.trim()) || currentUser.email;
        formHint.textContent = currentUser.role === 'ADMIN'
            ? `Signed in as ${name} (ADMIN) - assign this animal to a seller below.`
            : `New records will be created by: ${name} (${currentUser.role})`;
        submitBtn.disabled = false;
    } else {
        formHint.textContent = 'Sign in with Google to add records.';
        submitBtn.disabled = true;
    }
}

async function loadSellers(selectedEmail) {
    const select = document.getElementById('owner-email');
    if (!select) return;
    try {
        const response = await fetch('/api/auth/sellers');
        if (!response.ok) throw new Error('Could not load sellers');
        const sellers = await response.json();

        select.innerHTML = '';
        if (sellers.length === 0) {
            select.innerHTML = '<option value="" selected disabled>No sellers available - a USER must sign in first</option>';
            return;
        }
        select.innerHTML = '<option value="" selected disabled>Choose a seller...</option>';
        sellers.forEach(seller => {
            const option = document.createElement('option');
            option.value = seller.email;
            option.textContent = seller.name && seller.name.trim()
                ? seller.name
                : seller.email;
            select.appendChild(option);
        });
        if (selectedEmail) select.value = selectedEmail;
    } catch (error) {
        select.innerHTML = '<option value="" selected disabled>Could not load sellers</option>';
        console.error('Seller load error:', error);
    }
}

function updateBreedAndClassification() {
    const species = document.getElementById('species').value;
    const gender = document.getElementById('gender').value;
    const breedSelect = document.getElementById('breed');
    const classificationSelect = document.getElementById('classification');

    if (species) {
        breedSelect.disabled = false;
        breedSelect.innerHTML = '<option value="" selected disabled>Select Breed...</option>';

        (breedsBySpecies[species] || []).forEach(breed => {
            const option = document.createElement('option');
            option.value = breed;
            option.textContent = breed;
            breedSelect.appendChild(option);
        });
    } else {
        breedSelect.disabled = true;
        breedSelect.innerHTML = '<option value="" selected disabled>Select species first...</option>';
    }

    // Type (classification) depends on both species and gender
    classificationSelect.innerHTML = '';
    const types = (classificationBySpeciesAndGender[species] || {})[gender] || [];
    if (types.length > 0) {
        classificationSelect.innerHTML = '<option value="" selected disabled>Select Type...</option>';
        types.forEach(classification => {
            const option = document.createElement('option');
            option.value = classification;
            option.textContent = classification;
            classificationSelect.appendChild(option);
        });
    } else {
        classificationSelect.innerHTML = '<option value="" selected disabled>Select species and gender first...</option>';
    }
}

async function loadAnimalForEdit() {
    const params = new URLSearchParams(window.location.search);
    const id = params.get('id');
    if (!id) return;

    try {
        let animal;
        if (firebaseAnimalRepository) {
            animal = toLegacyAnimalShape(await firebaseAnimalRepository.getMyAnimal(id));
            firebasePhotoPaths = Array.isArray(animal.photoPaths) ? [...animal.photoPaths] : [];
            existingPhotoUrls = await Promise.all(firebasePhotoPaths.map(path =>
                firebaseAnimalRepository.getAnimalPhotoUrl(path)
            ));
            animal.photo_urls = existingPhotoUrls;
        } else {
            const response = await fetch(`/api/livestock/${encodeURIComponent(id)}`);
            if (response.status === 404) {
                showAlert('Record not found', 'danger');
                return;
            }
            if (!response.ok) {
                throw new Error('Could not load record');
            }
            animal = await response.json();
        }

        if (!firebaseAnimalRepository && !canModifyAnimal(animal)) {
            showAlert('You can only edit your own records', 'warning');
            return;
        }

        document.getElementById('livestock-id').value = animal.id;
        document.getElementById('species').value = animal.species;
        document.getElementById('gender').value = animal.gender;
        updateBreedAndClassification();
        document.getElementById('breed').value = animal.breed;
        // Keep the saved classification selectable even if it is not in the
        // gender-specific list (e.g. legacy records)
        const classificationSelect = document.getElementById('classification');
        if (animal.classification
            && !Array.from(classificationSelect.options).some(o => o.value === animal.classification)) {
            const option = document.createElement('option');
            option.value = animal.classification;
            option.textContent = animal.classification;
            classificationSelect.appendChild(option);
        }
        classificationSelect.value = animal.classification || '';
        document.getElementById('age').value = animal.age;
        document.getElementById('weight').value = animal.weight;
        document.getElementById('health-status').value = animal.health_status;
        document.getElementById('status').value = animal.status || 'ACTIVE';
        document.getElementById('date-of-birth').value = animal.date_of_birth || '';
        syncAgeWithDob(false);
        document.getElementById('acquisition-date').value = animal.acquisition_date || '';
        document.getElementById('production-type').value = animal.production_type || '';
        document.getElementById('vaccination-status').value = animal.vaccination_status || '';
        document.getElementById('location').value = animal.location || '';
        document.getElementById('color-markings').value = animal.color_markings || '';
        document.getElementById('dam-id').value = animal.dam_id || '';
        document.getElementById('sire-id').value = animal.sire_id || '';
        document.getElementById('offspring-ids').value = (animal.offspring_ids || []).join(', ');
        renderOwnershipHistory(animal.ownership_history || []);
        document.getElementById('id-tag').value = animal.id_tag || '';
        document.getElementById('rfid-tag').value = animal.rfid_tag || '';
        // The ID tag is fixed once the animal exists: it cannot be edited on
        // update, so make the field read-only and skip the duplicate check.
        const idTagInput = document.getElementById('id-tag');
        idTagInput.readOnly = true;
        idTagInput.classList.add('bg-light');
        idTagInput.title = 'ID tag cannot be changed after the animal is created';
        const idTagHint = document.getElementById('id-tag-hint');
        if (idTagHint) idTagHint.style.display = '';
        originalIdTag = animal.id_tag || '';
        document.getElementById('price').value = animal.price ?? '';
        document.getElementById('for-sale').checked = animal.for_sale !== false;
        document.getElementById('notes').value = animal.notes || '';
        existingPhotoUrls = Array.isArray(animal.photo_urls) ? [...animal.photo_urls] : [];
        renderPhotoPreview();

        // Preselect the current owner in the admin seller dropdown
        if (currentUser && currentUser.role === 'ADMIN' && animal.created_by_email) {
            const select = document.getElementById('owner-email');
            if (select && !Array.from(select.options).some(o => o.value === animal.created_by_email)) {
                const option = document.createElement('option');
                option.value = animal.created_by_email;
                option.textContent = animal.created_by
                    ? animal.created_by
                    : animal.created_by_email;
                select.appendChild(option);
            }
            if (select) select.value = animal.created_by_email;
        }

        document.getElementById('form-title').textContent = 'Edit Livestock';
        document.getElementById('submit-btn').textContent = 'Update Livestock';
    } catch (error) {
        showAlert('Error loading record: ' + error.message, 'danger');
    }
}

function renderOwnershipHistory(history) {
    const section = document.getElementById('ownership-history-section');
    const list = document.getElementById('ownership-history');
    if (!section || !list) return;
    list.replaceChildren();
    if (!Array.isArray(history) || history.length === 0) {
        section.hidden = true;
        return;
    }
    section.hidden = false;
    history.slice().reverse().forEach(event => {
        const item = document.createElement('div');
        item.className = 'list-group-item';
        const when = event.changed_at ? new Date(event.changed_at).toLocaleString() : 'Date unavailable';
        const from = event.from_owner || 'Initial registration';
        const to = event.to_owner || 'Unknown owner';
        item.textContent = `${when} · ${from} → ${to}${event.reason ? ' · ' + event.reason : ''}`;
        list.appendChild(item);
    });
}

function canModifyAnimal(animal) {
    if (!currentUser || currentUser.role === 'BUYER') return false;
    if (currentUser.role === 'ADMIN') return true;
    const ownerEmail = (animal.created_by_email || '').toLowerCase();
    if (ownerEmail && ownerEmail === currentUser.email.toLowerCase()) return true;
    const createdBy = (animal.created_by || '').toLowerCase();
    return createdBy === currentUser.email.toLowerCase()
        || (!!currentUser.name && createdBy === currentUser.name.toLowerCase());
}

async function isIdTagTaken(idTag, excludeId) {
    if (!idTag) return false;
    try {
        // Check across all statuses (active, sold and dead) so tags stay unique
        const response = await fetch('/api/livestock/?status=ALL&page=0&limit=100');
        if (!response.ok) return false;
        const animals = await response.json();
        const normalized = idTag.trim().toLowerCase();
        return animals.some(a =>
            (a.id_tag || '').trim().toLowerCase() === normalized
            && String(a.id) !== String(excludeId || ''));
    } catch (error) {
        return false;
    }
}

async function handleFormSubmit(e) {
    e.preventDefault();

    if (!currentUser) {
        showAlert('Please sign in with Google first', 'warning');
        return;
    }
    if (!syncAgeWithDob(true)) {
        return;
    }

    const id = document.getElementById('livestock-id').value;
    const method = id ? 'PUT' : 'POST';
    const endpoint = id ? `/api/livestock/${id}` : '/api/livestock/';

    const idTag = document.getElementById('id-tag').value.trim();
    const idTagUnchanged = id && originalIdTag
        && idTag.toLowerCase() === originalIdTag.trim().toLowerCase();
    if (!firebaseAnimalRepository && idTag && !idTagUnchanged && await isIdTagTaken(idTag, id)) {
        showAlert(`An animal with ID tag '${idTag}' already exists. ID tags must be unique.`, 'danger');
        return;
    }

    // Admins must assign new animals to a seller
    let ownerEmail = null;
    if (currentUser.role === 'ADMIN') {
        ownerEmail = document.getElementById('owner-email')?.value || '';
        if (!ownerEmail) {
            showAlert('Please choose the seller this animal belongs to', 'warning');
            return;
        }
    }

    const priceValue = document.getElementById('price').value;
    const animal = {
        species: document.getElementById('species').value,
        breed: document.getElementById('breed').value,
        age: parseInt(document.getElementById('age').value),
        weight: parseFloat(document.getElementById('weight').value),
        health_status: document.getElementById('health-status').value,
        status: document.getElementById('status').value,
        gender: document.getElementById('gender').value,
        classification: document.getElementById('classification').value,
        date_of_birth: document.getElementById('date-of-birth').value,
        acquisition_date: document.getElementById('acquisition-date').value,
        production_type: document.getElementById('production-type').value,
        vaccination_status: document.getElementById('vaccination-status').value,
        location: document.getElementById('location').value,
        color_markings: document.getElementById('color-markings').value.trim(),
        dam_id: document.getElementById('dam-id').value.trim() || null,
        sire_id: document.getElementById('sire-id').value.trim() || null,
        id_tag: idTag,
        rfid_tag: document.getElementById('rfid-tag').value.trim(),
        price: priceValue === '' ? null : parseFloat(priceValue),
        for_sale: document.getElementById('for-sale').checked,
        notes: document.getElementById('notes').value
    };
    if (ownerEmail) animal.owner_email = ownerEmail;

    try {
        if (firebaseAnimalRepository) {
            const savedId = await firebaseAnimalRepository.saveMyAnimal(animal, id || null);
            document.getElementById('livestock-id').value = savedId;
            while (selectedPhotos.length > 0) {
                const file = selectedPhotos[0];
                const uploaded = await firebaseAnimalRepository.uploadAnimalPhoto(savedId, file);
                firebasePhotoPaths.push(uploaded.path);
                existingPhotoUrls.push(uploaded.url);
                selectedPhotos.shift();
                renderPhotoPreview();
            }
            closePage();
            return;
        }

        const response = await fetch(endpoint, {
            method,
            headers: {
                'Content-Type': 'application/json'
            },
            body: JSON.stringify(animal)
        });

        if (!response.ok) {
            const error = await response.json();
            throw new Error(error.error || 'Save failed');
        }

        const savedRecord = await response.json();
        const savedId = id || savedRecord.id;
        if (savedId && selectedPhotos.length > 0) {
            await uploadPhotos(savedId);
        }

        closePage();
    } catch (error) {
        showAlert('Error saving record: ' + error.message, 'danger');
    }
}

/* ---------------- Photos ---------------- */

function handlePhotoSelection(event) {
    const files = Array.from(event.target.files || []);
    for (const file of files) {
        if (selectedPhotos.length + existingPhotoUrls.length >= MAX_PHOTOS) {
            showAlert(`You can attach at most ${MAX_PHOTOS} photos per animal.`, 'warning');
            break;
        }
        if (!file.type.startsWith('image/')) {
            showAlert(`'${file.name}' is not an image file.`, 'warning');
            continue;
        }
        if (file.size > MAX_PHOTO_BYTES) {
            showAlert(`'${file.name}' is larger than 5 MB.`, 'warning');
            continue;
        }
        selectedPhotos.push(file);
    }
    event.target.value = '';
    renderPhotoPreview();
}

function renderPhotoPreview() {
    const preview = document.getElementById('photo-preview');
    if (!preview) return;
    preview.innerHTML = '';

    existingPhotoUrls.forEach((url, index) => {
        const thumb = document.createElement('div');
        thumb.className = 'photo-thumb';
        const img = document.createElement('img');
        img.src = url;
        img.alt = `Photo ${index + 1}`;
        thumb.appendChild(img);
        const remove = document.createElement('button');
        remove.type = 'button';
        remove.className = 'photo-remove';
        remove.innerHTML = '<i class="bi bi-x"></i>';
        remove.title = 'Remove photo';
        remove.addEventListener('click', () => removeExistingPhoto(index));
        thumb.appendChild(remove);
        preview.appendChild(thumb);
    });

    selectedPhotos.forEach((file, index) => {
        const thumb = document.createElement('div');
        thumb.className = 'photo-thumb';
        const img = document.createElement('img');
        img.alt = file.name;
        img.src = URL.createObjectURL(file);
        thumb.appendChild(img);
        const remove = document.createElement('button');
        remove.type = 'button';
        remove.className = 'photo-remove';
        remove.innerHTML = '<i class="bi bi-x"></i>';
        remove.title = 'Remove photo';
        remove.addEventListener('click', () => {
            selectedPhotos.splice(index, 1);
            renderPhotoPreview();
        });
        thumb.appendChild(remove);
        preview.appendChild(thumb);
    });
}

async function removeExistingPhoto(index) {
    const url = existingPhotoUrls[index];
    const id = document.getElementById('livestock-id').value;
    if (!id) {
        existingPhotoUrls.splice(index, 1);
        renderPhotoPreview();
        return;
    }
    const photoId = url.substring(url.lastIndexOf('/') + 1);
    try {
        if (firebaseAnimalRepository) {
            const path = firebasePhotoPaths[index];
            await firebaseAnimalRepository.removeAnimalPhoto(id, path);
            firebasePhotoPaths.splice(index, 1);
            existingPhotoUrls.splice(index, 1);
            renderPhotoPreview();
            return;
        }
        const response = await fetch(`/api/livestock/${encodeURIComponent(id)}/photos/${encodeURIComponent(photoId)}`,
            { method: 'DELETE' });
        if (!response.ok) {
            const error = await response.json().catch(() => ({}));
            throw new Error(error.error || 'Could not remove the photo');
        }
        existingPhotoUrls.splice(index, 1);
        renderPhotoPreview();
    } catch (error) {
        showAlert(error.message, 'danger');
    }
}

async function uploadPhotos(livestockId) {
    let uploaded = 0;
    for (const file of selectedPhotos) {
        const formData = new FormData();
        formData.append('file', file);
        const response = await fetch(`/api/livestock/${encodeURIComponent(livestockId)}/photos`, {
            method: 'POST',
            body: formData
        });
        if (response.ok) {
            uploaded++;
            const result = await response.json().catch(() => ({}));
            if (Array.isArray(result.photo_urls)) {
                existingPhotoUrls = result.photo_urls;
            }
        }
    }
    if (uploaded < selectedPhotos.length) {
        showAlert(`The record was saved but ${selectedPhotos.length - uploaded} photo(s) could not be uploaded.`, 'warning');
    }
    selectedPhotos = [];
}

function syncAgeWithDob(showAlertOnInvalid) {
    const dobInput = document.getElementById('date-of-birth');
    const ageInput = document.getElementById('age');
    if (!dobInput || !ageInput) return false;

    const age = calculateAgeFromDateOfBirth(dobInput.value);
    if (age === null) {
        ageInput.value = '';
        if (showAlertOnInvalid) {
            showAlert('Please provide a valid date of birth (not in the future)', 'warning');
        }
        return false;
    }

    ageInput.value = age;
    return true;
}

