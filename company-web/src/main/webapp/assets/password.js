(() => {
  const form = document.getElementById('password-form');
  if (!form) return;
  const current = form.elements.namedItem('currentPassword');
  const next = form.elements.namedItem('newPassword');
  const confirmation = form.elements.namedItem('confirmPassword');
  function validate() {
    for (const input of [current, next, confirmation]) {
      input.setCustomValidity(new TextEncoder().encode(input.value).length > 72
        ? 'Use a shorter password (maximum 72 UTF-8 bytes).' : '');
    }
    if (!next.validationMessage && next.value && next.value === current.value)
      next.setCustomValidity('Choose a password different from the current password.');
    if (!next.validationMessage && next.value && !next.value.trim())
      next.setCustomValidity('Enter a password containing at least one non-space character.');
    if (!confirmation.validationMessage && confirmation.value !== next.value)
      confirmation.setCustomValidity('The new passwords must match.');
  }
  form.addEventListener('input', validate);
  form.addEventListener('submit', event => {
    validate();
    if (!form.reportValidity()) event.preventDefault();
  });
})();
