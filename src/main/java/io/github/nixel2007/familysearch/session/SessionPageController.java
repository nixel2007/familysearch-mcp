package io.github.nixel2007.familysearch.session;

import io.github.nixel2007.familysearch.client.FamilySearchException;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * The owner's page: hands out the userscript and accepts a token by hand.
 */
@Controller
@RequestMapping("/session")
class SessionPageController {

	private static final String VIEW = "session";

	private final FamilySearchSession session;

	private final Userscript userscript;

	SessionPageController(FamilySearchSession session, Userscript userscript) {
		this.session = session;
		this.userscript = userscript;
	}

	@ModelAttribute("userscript")
	String userscript() {
		return this.userscript.render();
	}

	@GetMapping
	String show() {
		return VIEW;
	}

	@PostMapping
	String submit(@RequestParam String token, Model model) {
		try {
			model.addAttribute("user", this.session.replace(token));
		}
		catch (IllegalArgumentException | FamilySearchException ex) {
			model.addAttribute("error", ex.getMessage());
		}
		return VIEW;
	}

}
