package com.example.Lost.Found;

import com.example.Lost.Found.entity.Role;
import com.example.Lost.Found.entity.Item;
import com.example.Lost.Found.entity.User;
import com.example.Lost.Found.enums.ItemCategory;
import com.example.Lost.Found.enums.ItemType;
import com.example.Lost.Found.repo.ItemRepository;
import com.example.Lost.Found.repo.UserRepository;
import com.example.Lost.Found.security.JwtService;
import com.example.Lost.Found.service.ItemService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.http.MediaType;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:lostfound;DB_CLOSE_DELAY=-1",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"spring.datasource.driver-class-name=org.h2.Driver",
		"spring.mail.host=localhost",
		"spring.mail.port=25",
		"spring.mail.username=test@example.com",
		"spring.mail.password=test",
		"app.admin.enabled=false",
		"app.mail.console=true",
		"app.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
})
@AutoConfigureMockMvc
class ApplicationTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private ItemRepository itemRepository;

	@Autowired
	private JwtService jwtService;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private ItemService itemService;

	@Test
	void contextLoads() {
	}

	@Test
	void openApiDocumentationIsPublic() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk());
	}

	@Test
	void registrationIsPublic() throws Exception {
		mockMvc.perform(post("/api/auth/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "fullName": "Test User",
								  "email": "registration-test@example.com",
								  "password": "password123"
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
	}

	@Test
	void frontendRegistrationPreflightIsAllowed() throws Exception {
		mockMvc.perform(options("/api/auth/register")
						.header("Origin", "http://localhost:5173")
						.header("Access-Control-Request-Method", "POST")
						.header("Access-Control-Request-Headers", "content-type"))
				.andExpect(status().isOk())
				.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
	}

	@Test
	void legacyUploadedImagesRemainAvailable() throws Exception {
		String name = UUID.randomUUID() + ".png";
		byte[] image = new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0, 0};
		Path uploadDirectory = Path.of("uploads");
		Path imagePath = uploadDirectory.resolve(name);
		Files.createDirectories(uploadDirectory);
		Files.write(imagePath, image);

		try {
			mockMvc.perform(get("/uploads/" + name))
					.andExpect(status().isOk())
					.andExpect(content().contentType(MediaType.IMAGE_PNG))
					.andExpect(content().bytes(image));
		} finally {
			Files.deleteIfExists(imagePath);
		}
	}

	@Test
	void unverifiedUserCanLogIn() throws Exception {
		String email = "unverified-" + UUID.randomUUID() + "@example.com";
		User user = new User();
		user.setFullName("Unverified User");
		user.setEmail(email);
		user.setPassword(passwordEncoder.encode("password123"));
		user.setRole(Role.STUDENT);
		user.setEmailVerified(false);
		userRepository.save(user);

		mockMvc.perform(post("/api/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "email": "%s",
								  "password": "password123"
								}
								""".formatted(email)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.accessToken").isNotEmpty())
				.andExpect(jsonPath("$.refreshToken").isNotEmpty());
	}

	@Test
	void itemSearchCombinesTextTypeCategoryAndDateFilters() throws Exception {
		String email = "item-search-" + UUID.randomUUID() + "@example.com";
		User user = new User();
		user.setFullName("Search User");
		user.setEmail(email);
		user.setPassword(passwordEncoder.encode("password123"));
		user.setRole(Role.STUDENT);
		user = userRepository.save(user);

		LocalDate today = LocalDate.now();
		saveItem(user, ItemType.LOST, ItemCategory.WALLET, today);
		saveItem(user, ItemType.FOUND, ItemCategory.WALLET, today);
		saveItem(user, ItemType.LOST, ItemCategory.BOOKS, today);
		saveItem(user, ItemType.LOST, ItemCategory.WALLET, today.minusDays(1));

		mockMvc.perform(get("/api/items")
						.param("q", "wallet blue token")
						.param("type", "LOST")
						.param("category", "WALLET")
						.param("from", today.toString())
						.param("to", today.toString())
						.header("Authorization", "Bearer " + jwtService.generateAccessToken(user)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].category").value("WALLET"));
	}

	@Test
	void nearbyItemSearchFiltersByRadiusAndSortsByDistance() throws Exception {
		String email = "nearby-search-" + UUID.randomUUID() + "@example.com";
		User user = new User();
		user.setFullName("Nearby User");
		user.setEmail(email);
		user.setPassword(passwordEncoder.encode("password123"));
		user.setRole(Role.STUDENT);
		user = userRepository.save(user);

		savePinnedItem(user, "Nearest item", 6.9, 79.8);
		savePinnedItem(user, "Nearby item", 6.9002, 79.8);
		savePinnedItem(user, "Outside radius", 7.0, 79.8);

		mockMvc.perform(get("/api/items")
						.param("lat", "6.9")
						.param("lng", "79.8")
						.param("radius", "500")
						.param("sort", "nearest")
						.header("Authorization", "Bearer " + jwtService.generateAccessToken(user)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(2))
				.andExpect(jsonPath("$.content[0].title").value("Nearest item"))
				.andExpect(jsonPath("$.content[0].distanceMeters").value(0));
	}

	@Test
	void foundItemCreationPersistsQuestionsAndMakesItemClaimable() throws Exception {
		String ownerEmail = "found-owner-" + UUID.randomUUID() + "@example.com";
		User owner = saveUser(ownerEmail, "Found Owner");
		User viewer = saveUser("found-viewer-" + UUID.randomUUID() + "@example.com", "Found Viewer");
		String itemData = """
				{
				  "type": "FOUND",
				  "title": "Blue bottle",
				  "description": "Blue bottle with a sticker",
				  "category": "OTHER",
				  "eventDate": "%s",
				  "locationText": "Library",
				  "foundHandling": "WITH_FINDER",
				  "questions": [{"question": "Sticker color?", "answer": "Green"}]
				}
				""".formatted(LocalDate.now());
		MockMultipartFile data = new MockMultipartFile(
				"data", "", "application/json", itemData.getBytes(StandardCharsets.UTF_8));
		MockMultipartFile image = new MockMultipartFile(
				"images", "item.png", "image/png",
				new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0, 0});

		String response = mockMvc.perform(multipart("/api/items")
						.file(data)
						.file(image)
						.header("Authorization", "Bearer " + jwtService.generateAccessToken(owner)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.questions[0].question").value("Sticker color?"))
				.andReturn()
				.getResponse()
				.getContentAsString();
		Long itemId = new ObjectMapper().readTree(response).get("id").asLong();

		mockMvc.perform(get("/api/items/" + itemId)
						.header("Authorization", "Bearer " + jwtService.generateAccessToken(viewer)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.claimable").value(true))
				.andExpect(jsonPath("$.questions").isEmpty());

		itemService.delete(ownerEmail, itemId);
	}

	private User saveUser(String email, String name) {
		User user = new User();
		user.setFullName(name);
		user.setEmail(email);
		user.setPassword(passwordEncoder.encode("password123"));
		user.setRole(Role.STUDENT);
		return userRepository.save(user);
	}

	private void saveItem(User owner, ItemType type, ItemCategory category, LocalDate eventDate) {
		Item item = new Item();
		item.setType(type);
		item.setTitle("Blue bag");
		item.setDescription("Lost token");
		item.setCategory(category);
		item.setEventDate(eventDate);
		item.setLocationText("Library");
		item.setPostedBy(owner);
		itemRepository.save(item);
	}

	private void savePinnedItem(User owner, String title, double latitude, double longitude) {
		Item item = new Item();
		item.setType(ItemType.LOST);
		item.setTitle(title);
		item.setDescription("Campus item");
		item.setCategory(ItemCategory.OTHER);
		item.setEventDate(LocalDate.now());
		item.setLocationText("Campus");
		item.setPostedBy(owner);
		item.setLatitude(latitude);
		item.setLongitude(longitude);
		itemRepository.save(item);
	}
}
