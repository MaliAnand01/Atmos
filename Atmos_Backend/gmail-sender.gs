// Sends Atmos emails from your own Gmail. Paste this into a project at script.google.com.
// Project Settings > Script Properties: add MAIL_SECRET, the same value the backend has.
// Deploy > New deployment > Web app. Execute as: Me. Who has access: Anyone.

function doPost(e) {
  try {
    const secret = PropertiesService.getScriptProperties().getProperty('MAIL_SECRET');
    const mail = JSON.parse(e.postData.contents);
    if (!secret || mail.secret !== secret) return reply({ ok: false, error: 'Wrong or missing MAIL_SECRET' });
    MailApp.sendEmail({ to: mail.to, subject: mail.subject, htmlBody: mail.html, name: 'Atmos' });
    return reply({ ok: true });
  } catch (err) {
    return reply({ ok: false, error: String(err) });
  }
}

function reply(result) {
  return ContentService.createTextOutput(JSON.stringify(result)).setMimeType(ContentService.MimeType.JSON);
}

// Run this once from the editor: it asks for permission and sends you a test email.
function sendTest() {
  MailApp.sendEmail({ to: Session.getEffectiveUser().getEmail(), subject: 'Atmos email works', htmlBody: 'You can deploy the script now.', name: 'Atmos' });
}
