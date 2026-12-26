package io.github.nixel2007.familysearch.session;

import java.security.Principal;

import io.github.nixel2007.familysearch.client.FamilySearchException;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * A person's own page: hands out their userscript and accepts a token by hand.
 */
@Controller
@RequestMapping("/session")
class SessionPageController {

	private static final String VIEW = "session";

	private final FamilySearchSessions sessions;

	private final Userscript userscript;

	SessionPageController(FamilySearchSessions sessions, Userscript userscript) {
		this.sessions = sessions;
		this.userscript = userscript;
	}

	@ModelAttribute("email")
	String email(Principal person) {
		return person.getName();
	}

	@ModelAttribute("userscript")
	String userscript(Principal person) {
		return this.userscript.render(person.getName());
	}

	@GetMapping
	String show() {
		return VIEW;
	}

	@PostMapping
	String submit(@RequestParam String token, Principal person, Model model) {
		try {
			model.addAttribute("user", this.sessions.replace(person.getName(), token));
		}
		catch (IllegalArgumentException | FamilySearchException ex) {
			model.addAttribute("error", ex.getMessage());
		}
		return VIEW;
	}

}
