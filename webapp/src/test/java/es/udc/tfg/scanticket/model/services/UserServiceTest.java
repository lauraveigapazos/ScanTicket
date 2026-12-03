package es.udc.tfg.scanticket.model.services;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;

import jakarta.transaction.Transactional;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit4.SpringRunner;

import es.udc.tfg.scanticket.model.common.exceptions.DuplicateInstanceException;
import es.udc.tfg.scanticket.model.common.exceptions.InstanceNotFoundException;
import es.udc.tfg.scanticket.model.entities.User;
import es.udc.tfg.scanticket.model.entities.UserDao;
import es.udc.tfg.scanticket.model.services.exceptions.IncorrectLoginException;
import es.udc.tfg.scanticket.model.services.exceptions.IncorrectPasswordException;
import es.udc.tfg.scanticket.model.services.exceptions.InvalidPasswordResetTokenException;

/**
 * The Class UserServiceTest.
 */
@RunWith(SpringRunner.class)
@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class UserServiceTest {

	private static final Long NON_EXISTENT_ID = -1L;

	/** The user service. */
	@Autowired
	private UserService userService;

	@Autowired
	private UserDao userDao;

	@Autowired
	private BCryptPasswordEncoder passwordEncoder;

	@MockBean
	private EmailService emailService;

	/**
	 * Creates the user.
	 *
	 * @param userName the user name
	 * @return the user
	 */
	private User createUser(String userName) {
		return new User(userName, "password", "firstName", "lastName", userName + "@" + userName + ".com");
	}

	private User signUp(String userName) throws DuplicateInstanceException {
		User user = createUser(userName);
		userService.signUp(user);
		return user;
	}

	private void setResetToken(User user, String token, LocalDateTime expiration) {
		user.setPasswordResetToken(token);
		user.setPasswordResetTokenExpiration(expiration);
		userDao.save(user);
	}

	/**
	 * Test sign up and login from id.
	 *
	 * @throws DuplicateInstanceException the duplicate instance exception
	 * @throws InstanceNotFoundException  the instance not found exception
	 */
	@Test
	public void testSignUpAndLoginFromId() throws DuplicateInstanceException, InstanceNotFoundException {

		User user = createUser("user");

		userService.signUp(user);

		User loggedInUser = userService.loginFromId(user.getId());

		assertEquals(user, loggedInUser);
		assertEquals(User.RoleType.USER, user.getRole());

	}

	@Test
	public void testSignUp_HashesPassword() throws DuplicateInstanceException {

		User user = signUp("user");

		assertNotEquals("password", user.getPassword());
		assertTrue(passwordEncoder.matches("password", user.getPassword()));

	}

	@Test
	public void testSignUp_DuplicateUserName() throws DuplicateInstanceException {

		signUp("user");

		assertThrows(DuplicateInstanceException.class, () -> userService.signUp(createUser("user")));

	}

	@Test
	public void testLogin_Ok() throws Exception {

		User user = signUp("user");

		assertEquals(user, userService.login("user", "password"));

	}

	@Test
	public void testLogin_WrongPassword() throws DuplicateInstanceException {

		signUp("user");

		assertThrows(IncorrectLoginException.class, () -> userService.login("user", "wrong"));

	}

	@Test
	public void testLogin_UnknownUser() {
		assertThrows(IncorrectLoginException.class, () -> userService.login("ghost", "password"));
	}

	@Test
	public void testLoginFromId_NonExistent() {
		assertThrows(InstanceNotFoundException.class, () -> userService.loginFromId(NON_EXISTENT_ID));
	}

	@Test
	public void testFindUserById() throws Exception {

		User user = signUp("user");

		assertEquals(user, userService.findUserById(user.getId()));
		assertThrows(InstanceNotFoundException.class, () -> userService.findUserById(NON_EXISTENT_ID));

	}

	@Test
	public void testUpdateProfile() throws Exception {

		User user = signUp("user");
		byte[] picture = { 1, 2, 3 };

		userService.updateProfile(user.getId(), "New", "Name", "new@test.com", picture);

		User updated = userService.loginFromId(user.getId());
		assertEquals("New", updated.getFirstName());
		assertEquals("Name", updated.getLastName());
		assertEquals("new@test.com", updated.getEmail());
		assertArrayEquals(picture, updated.getProfilePicture());

	}

	@Test
	public void testUpdateProfile_NonExistent() {
		assertThrows(InstanceNotFoundException.class,
				() -> userService.updateProfile(NON_EXISTENT_ID, "New", "Name", "new@test.com", null));
	}

	@Test
	public void testChangePassword() throws Exception {

		User user = signUp("user");

		userService.changePassword(user.getId(), "password", "newPassword");

		assertNotNull(userService.login("user", "newPassword"));

	}

	@Test
	public void testChangePassword_IncorrectOldPassword() throws DuplicateInstanceException {

		User user = signUp("user");

		assertThrows(IncorrectPasswordException.class,
				() -> userService.changePassword(user.getId(), "wrong", "newPassword"));

	}

	@Test
	public void testChangePassword_NonExistent() {
		assertThrows(InstanceNotFoundException.class,
				() -> userService.changePassword(NON_EXISTENT_ID, "password", "newPassword"));
	}

	@Test
	public void testRequestPasswordReset() throws Exception {

		User user = signUp("user");

		userService.requestPasswordReset(user.getEmail());

		assertNotNull(user.getPasswordResetToken());
		assertTrue(user.getPasswordResetTokenExpiration().isAfter(LocalDateTime.now()));
		verify(emailService).sendPasswordResetEmail(eq(user.getEmail()), contains(user.getPasswordResetToken()));

	}

	@Test
	public void testRequestPasswordReset_UnknownEmail() {

		assertThrows(InstanceNotFoundException.class, () -> userService.requestPasswordReset("ghost@test.com"));
		verify(emailService, never()).sendPasswordResetEmail(anyString(), anyString());

	}

	@Test
	public void testResetPassword() throws Exception {

		User user = signUp("user");
		setResetToken(user, "token", LocalDateTime.now().plusHours(1));

		userService.resetPassword("token", "newPassword");

		assertNotNull(userService.login("user", "newPassword"));
		assertNull(user.getPasswordResetToken());
		assertNull(user.getPasswordResetTokenExpiration());

	}

	@Test
	public void testResetPassword_TokenIsSingleUse() throws Exception {

		User user = signUp("user");
		setResetToken(user, "token", LocalDateTime.now().plusHours(1));

		userService.resetPassword("token", "newPassword");

		assertThrows(InvalidPasswordResetTokenException.class, () -> userService.resetPassword("token", "other"));

	}

	@Test
	public void testResetPassword_UnknownToken() {
		assertThrows(InvalidPasswordResetTokenException.class, () -> userService.resetPassword("unknown", "newPassword"));
	}

	@Test
	public void testResetPassword_ExpiredToken() throws Exception {

		User user = signUp("user");
		setResetToken(user, "token", LocalDateTime.now().minusMinutes(1));

		assertThrows(InvalidPasswordResetTokenException.class, () -> userService.resetPassword("token", "newPassword"));
		assertNotNull(userService.login("user", "password"));

	}

	@Test
	public void testResetPassword_NoExpiration() throws Exception {

		User user = signUp("user");
		setResetToken(user, "token", null);

		assertThrows(InvalidPasswordResetTokenException.class, () -> userService.resetPassword("token", "newPassword"));

	}

}
