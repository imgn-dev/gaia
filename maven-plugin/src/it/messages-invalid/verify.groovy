// The translation has a message without a method and a plural form French does not have: the build fails.
def log = new File(basedir, 'build.log').text
assert log.contains(':check-messages (default) @ messages-invalid')
assert log.contains('CartMessages_fr.properties: the message extra is no method of CartMessages')
assert log.contains('CartMessages_fr.properties: the message itemCount is not valid: The argument count has a message'
        + ' for the plural form few, which French does not have')
assert log.contains('2 errors in the translations of the messages')
