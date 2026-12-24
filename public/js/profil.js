/**
 * Profilbild auswählen und zuschneiden (profil.html.twig).
 */
let croppieInstance = null;
const profileImageInput = document.getElementById('profile_image_input');
const cropModal = document.getElementById('cropModal');
const cropContainer = document.getElementById('crop-container');
const cropDataInput = document.getElementById('crop_data_input');
const profileImageForm = document.getElementById('profile-image-form');

profileImageInput.addEventListener('change', function() {
    if (this.files && this.files[0]) {
        const reader = new FileReader();
        reader.onload = function(e) {
            openCropModal(e.target.result);
        }
        reader.readAsDataURL(this.files[0]);
    }
});

function openCropModal(imageSrc) {
    cropModal.style.display = 'flex';
    history.pushState({cropModalOpen: true}, '');

    if (croppieInstance) {
        croppieInstance.destroy();
    }

    croppieInstance = new Croppie(cropContainer, {
        viewport: { width: 200, height: 200, type: 'circle' },
        boundary: { width: 250, height: 250 },
        showZoomer: true,
        enableOrientation: true
    });

    croppieInstance.bind({
        url: imageSrc
    });
}

document.getElementById('save-crop').addEventListener('click', function() {
    const data = croppieInstance.get();
    cropDataInput.value = data.points.join(',');
    profileImageForm.submit();
});

function closeCropModal(fromHistory = false) {
    cropModal.style.display = 'none';
    if (!fromHistory && history.state && history.state.cropModalOpen) {
        history.back();
    }
}

window.addEventListener('popstate', function () {
    if (cropModal.style.display === 'flex') {
        closeCropModal(true);
    }
});
