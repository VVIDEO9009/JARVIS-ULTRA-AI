# Android permissions and user control

फोन के feature के अनुसार runtime permission और स्पष्ट consent चाहिए:
- Microphone: voice input
- Camera / Photos: image capture or selection
- Notifications: reminders and status alerts
- Calendar: read/write only if user enables calendar integration
- Accessibility: only for an explicitly enabled automation service; never silently enable it

Sensitive actions (send message, delete file, purchase, submit form, change settings) must show a confirmation screen. This starter does not perform those actions.
