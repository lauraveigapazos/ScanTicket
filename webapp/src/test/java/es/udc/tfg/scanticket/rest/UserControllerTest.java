package es.udc.tfg.scanticket.rest;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;

import es.udc.tfg.scanticket.model.entities.User;
import es.udc.tfg.scanticket.model.entities.User.RoleType;
import es.udc.tfg.scanticket.model.entities.UserDao;
import es.udc.tfg.scanticket.model.services.EmailService;
import es.udc.tfg.scanticket.rest.common.JwtGenerator;
import es.udc.tfg.scanticket.rest.common.JwtInfo;
import es.udc.tfg.scanticket.rest.dtos.ChangePasswordParamsDto;
import es.udc.tfg.scanticket.rest.dtos.ForgotPasswordParamsDto;
import es.udc.tfg.scanticket.rest.dtos.LoginParamsDto;
import es.udc.tfg.scanticket.rest.dtos.ResetPasswordParamsDto;
import es.udc.tfg.scanticket.rest.dtos.UserDto;

/**
 * MockMvc tests for every UserController endpoint, including the JWT filter and the error handlers.
 */
@RunWith(SpringRunner.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class UserControllerTest {

	private static final String PASSWORD = "password";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper mapper;

	@Autowired
	private BCryptPasswordEncoder passwordEncoder;

	@Autowired
	private UserDao userDao;

	@Autowired
	private JwtGenerator jwtGenerator;

	@MockBean
	private EmailService emailService;

	private User createUser(String userName) {

		User user = new User(userName, passwordEncoder.encode(PASSWORD), "First", "Last", userName + "@test.com");
		user.setRole(RoleType.USER);

		return userDao.save(user);

	}

	private String tokenFor(User user) {
		return jwtGenerator.generate(new JwtInfo(user.getId(), user.getUserName(), user.getRole().toString()));
	}

	private ResultActions perform(MockHttpServletRequestBuilder request, Object body) throws Exception {
		return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body)));
	}

	private UserDto signUpDto(String userName) {

		UserDto dto = new UserDto();
		dto.setUserName(userName);
		dto.setPassword(PASSWORD);
		dto.setFirstName("First");
		dto.setLastName("Last");
		dto.setEmail(userName + "@test.com");

		return dto;

	}

	private LoginParamsDto loginParams(String userName, String password) {

		LoginParamsDto params = new LoginParamsDto();
		params.setUserName(userName);
		params.setPassword(password);

		return params;

	}

	private ChangePasswordParamsDto changePasswordParams(String oldPassword, String newPassword) {

		ChangePasswordParamsDto params = new ChangePasswordParamsDto();
		params.setOldPassword(oldPassword);
		params.setNewPassword(newPassword);

		return params;

	}

	@Test
	public void testSignUp_Created() throws Exception {

		perform(post("/api/users/signUp"), signUpDto("newUser"))
				.andExpect(status().isCreated())
				.andExpect(header().exists("Location"))
				.andExpect(jsonPath("$.serviceToken").isNotEmpty())
				.andExpect(jsonPath("$.user.userName").value("newUser"))
				.andExpect(jsonPath("$.user.role").value("USER"));

	}

	@Test
	public void testSignUp_DuplicateUserName() throws Exception {

		createUser("taken");

		perform(post("/api/users/signUp"), signUpDto("taken"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.globalError").isNotEmpty());

	}

	@Test
	public void testSignUp_InvalidFields() throws Exception {

		UserDto dto = signUpDto("newUser");
		dto.setEmail("not-an-email");
		dto.setFirstName("");

		perform(post("/api/users/signUp"), dto)
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors.length()").value(2));

	}

	@Test
	public void testSignUp_NullFields() throws Exception {

		mockMvc.perform(post("/api/users/signUp").contentType(MediaType.APPLICATION_JSON)
				.content("{\"userName\":null,\"password\":\"password\",\"firstName\":null,"
						+ "\"lastName\":null,\"email\":null}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors.length()").value(4));

	}

	@Test
	public void testLogin_NullUserName() throws Exception {

		mockMvc.perform(post("/api/users/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"userName\":null,\"password\":\"password\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors[0].fieldName").value("userName"));

	}

	@Test
	public void testLogin_Ok() throws Exception {

		createUser("user");

		perform(post("/api/users/login"), loginParams("user", PASSWORD))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.serviceToken").isNotEmpty())
				.andExpect(jsonPath("$.user.userName").value("user"));

	}

	@Test
	public void testLogin_WrongPassword() throws Exception {

		createUser("user");

		perform(post("/api/users/login"), loginParams("user", "wrong"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.globalError").isNotEmpty());

	}

	@Test
	public void testLogin_UnknownUser() throws Exception {

		perform(post("/api/users/login"), loginParams("ghost", PASSWORD))
				.andExpect(status().isNotFound());

	}

	@Test
	public void testLogin_MissingFields() throws Exception {

		perform(post("/api/users/login"), new LoginParamsDto())
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors.length()").value(2));

	}

	@Test
	public void testLoginFromServiceToken_Ok() throws Exception {

		User user = createUser("user");
		String token = tokenFor(user);

		mockMvc.perform(post("/api/users/loginFromServiceToken").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.serviceToken").value(token))
				.andExpect(jsonPath("$.user.id").value(user.getId()));

	}

	@Test
	public void testLoginFromServiceToken_InvalidToken() throws Exception {

		mockMvc.perform(post("/api/users/loginFromServiceToken").header("Authorization", "Bearer not.a.jwt"))
				.andExpect(status().isUnauthorized());

	}

	@Test
	public void testLoginFromServiceToken_NoToken() throws Exception {

		mockMvc.perform(post("/api/users/loginFromServiceToken"))
				.andExpect(status().isBadRequest());

	}

	@Test
	public void testLoginFromServiceToken_DeletedUser() throws Exception {

		User user = createUser("user");
		String token = tokenFor(user);
		userDao.delete(user);

		mockMvc.perform(post("/api/users/loginFromServiceToken").header("Authorization", "Bearer " + token))
				.andExpect(status().isNotFound());

	}

	@Test
	public void testNonBearerAuthorizationHeader_IsIgnored() throws Exception {

		mockMvc.perform(put("/api/users/1").header("Authorization", "Basic dXNlcjpwYXNz")
				.contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isForbidden());

	}

	@Test
	public void testUpdateProfile_Ok() throws Exception {

		User user = createUser("user");
		UserDto dto = new UserDto();
		dto.setFirstName("New");
		dto.setLastName("Name");
		dto.setEmail("new@test.com");

		perform(put("/api/users/" + user.getId()).header("Authorization", "Bearer " + tokenFor(user)), dto)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.firstName").value("New"))
				.andExpect(jsonPath("$.lastName").value("Name"))
				.andExpect(jsonPath("$.email").value("new@test.com"));

	}

	@Test
	public void testUpdateProfile_OtherUser() throws Exception {

		User user = createUser("user");
		User other = createUser("other");
		UserDto dto = new UserDto();
		dto.setFirstName("New");
		dto.setLastName("Name");
		dto.setEmail("new@test.com");

		perform(put("/api/users/" + other.getId()).header("Authorization", "Bearer " + tokenFor(user)), dto)
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.globalError").isNotEmpty());

	}

	@Test
	public void testUpdateProfile_InvalidEmail() throws Exception {

		User user = createUser("user");
		UserDto dto = new UserDto();
		dto.setFirstName("New");
		dto.setLastName("Name");
		dto.setEmail("not-an-email");

		perform(put("/api/users/" + user.getId()).header("Authorization", "Bearer " + tokenFor(user)), dto)
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors[0].fieldName").value("email"));

	}

	@Test
	public void testChangePassword_Ok() throws Exception {

		User user = createUser("user");

		perform(post("/api/users/" + user.getId() + "/changePassword")
				.header("Authorization", "Bearer " + tokenFor(user)), changePasswordParams(PASSWORD, "newPassword"))
				.andExpect(status().isNoContent());

		assertTrue(passwordEncoder.matches("newPassword", userDao.findById(user.getId()).get().getPassword()));

	}

	@Test
	public void testChangePassword_WrongOldPassword() throws Exception {

		User user = createUser("user");

		perform(post("/api/users/" + user.getId() + "/changePassword")
				.header("Authorization", "Bearer " + tokenFor(user)), changePasswordParams("wrong", "newPassword"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.globalError").isNotEmpty());

	}

	@Test
	public void testChangePassword_OtherUser() throws Exception {

		User user = createUser("user");
		User other = createUser("other");

		perform(post("/api/users/" + other.getId() + "/changePassword")
				.header("Authorization", "Bearer " + tokenFor(user)), changePasswordParams(PASSWORD, "newPassword"))
				.andExpect(status().isForbidden());

	}

	@Test
	public void testChangePassword_Unauthenticated() throws Exception {

		perform(post("/api/users/1/changePassword"), changePasswordParams(PASSWORD, "newPassword"))
				.andExpect(status().isForbidden());

	}

	@Test
	public void testForgotPassword_Ok() throws Exception {

		createUser("user");

		perform(post("/api/users/forgotPassword"), new ForgotPasswordParamsDto("user@test.com"))
				.andExpect(status().isNoContent());

		verify(emailService).sendPasswordResetEmail(eq("user@test.com"), anyString());

	}

	@Test
	public void testForgotPassword_UnknownEmail() throws Exception {

		perform(post("/api/users/forgotPassword"), new ForgotPasswordParamsDto("ghost@test.com"))
				.andExpect(status().isNotFound());

	}

	@Test
	public void testResetPassword_Ok() throws Exception {

		User user = createUser("user");
		user.setPasswordResetToken("valid-token");
		user.setPasswordResetTokenExpiration(LocalDateTime.now().plusHours(1));

		perform(post("/api/users/resetPassword"), new ResetPasswordParamsDto("valid-token", "newPassword"))
				.andExpect(status().isNoContent());

		User updated = userDao.findById(user.getId()).get();
		assertTrue(passwordEncoder.matches("newPassword", updated.getPassword()));
		assertNull(updated.getPasswordResetToken());

	}

	@Test
	public void testResetPassword_InvalidToken() throws Exception {

		perform(post("/api/users/resetPassword"), new ResetPasswordParamsDto("unknown-token", "newPassword"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.globalError").isNotEmpty());

	}

}
