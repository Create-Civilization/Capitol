package com.createcivilization.capitol.common.data;

import java.util.Locale;

// What a mail is addressed to; the sender needs a different permission for each kind
public enum MailTargetKind {

	MEMBERS,
	ROLES,
	WHOLE_TEAM,
	EXTERNAL;

	public static MailTargetKind fromName(String name) {
		for (MailTargetKind kind : values()) {
			if (kind.name().equalsIgnoreCase(name)) return kind;
		}
		return MEMBERS;
	}

	// The lang key the Manager GUI's kind tabs and their labels use, so both sides say it the same way
	public String labelKey() {
		return "screen.capitol.manager.mail.kind." + name().toLowerCase(Locale.ROOT);
	}
}
