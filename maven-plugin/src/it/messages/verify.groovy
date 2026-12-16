// The translation is valid: the build passes, and warns of the message it leaves to the root file, as asked.
def log = new File(basedir, 'build.log').text
assert log.contains(':check-messages (default) @ messages')
assert log.contains('CartMessages_fr.properties: has no translation of title, read from the root file')
assert !log.contains('[ERROR]')
