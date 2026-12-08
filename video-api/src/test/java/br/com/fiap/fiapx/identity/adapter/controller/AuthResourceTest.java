package br.com.fiap.fiapx.identity.adapter.controller;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import br.com.fiap.fiapx.shared.infrastructure.wiring.PlatformResource;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.smallrye.jwt.auth.principal.JWTParser;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

@QuarkusTest
@QuarkusTestResource(PlatformResource.class)
class AuthResourceTest {

    @Inject
    JWTParser parser;

    @Test
    void registers_a_user_and_issues_a_token_whose_subject_is_the_username() throws Exception {
        String username = register("rm100001");

        String accessToken = given().contentType(ContentType.JSON)
                .body("{\"username\":\"%s\",\"password\":\"segredo123\"}".formatted(username))
                .when().post("/auth/login")
                .then().statusCode(200)
                .body("tokenType", is("Bearer"))
                .body("expiresInSeconds", is(3600))
                .body("accessToken", notNullValue())
                .extract().path("accessToken");

        assertEquals(username, parser.parse(accessToken).getSubject());

        given().auth().oauth2(accessToken).when().get("/videos").then().statusCode(200);
    }

    @Test
    void registering_the_same_username_twice_is_409() {
        String username = register("rm100002");

        given().contentType(ContentType.JSON)
                .body(registration(username))
                .when().post("/auth/register")
                .then().statusCode(409).body("error", is("username_taken"));
    }

    @Test
    void a_wrong_password_is_401() {
        String username = register("rm100003");

        given().contentType(ContentType.JSON)
                .body("{\"username\":\"%s\",\"password\":\"senha-errada\"}".formatted(username))
                .when().post("/auth/login")
                .then().statusCode(401).body("error", is("unauthorized"));
    }

    @Test
    void an_unknown_username_is_401_with_the_same_body_as_a_wrong_password() {
        given().contentType(ContentType.JSON)
                .body("{\"username\":\"rm100004\",\"password\":\"segredo123\"}")
                .when().post("/auth/login")
                .then().statusCode(401)
                .body("error", is("unauthorized"))
                .body("message", is("usuario ou senha invalidos"));
    }

    @Test
    void an_invalid_email_is_400() {
        given().contentType(ContentType.JSON)
                .body("{\"username\":\"rm100005\",\"email\":\"nao-e-email\",\"password\":\"segredo123\"}")
                .when().post("/auth/register")
                .then().statusCode(400);
    }

    @Test
    void a_password_shorter_than_eight_characters_is_400() {
        given().contentType(ContentType.JSON)
                .body("{\"username\":\"rm100006\",\"email\":\"rm100006@fiap.com.br\",\"password\":\"curta\"}")
                .when().post("/auth/register")
                .then().statusCode(400);
    }

    private String register(String username) {
        given().contentType(ContentType.JSON)
                .body(registration(username))
                .when().post("/auth/register")
                .then().statusCode(201)
                .body("username", is(username))
                .body("id", notNullValue());
        return username;
    }

    private String registration(String username) {
        return "{\"username\":\"%s\",\"email\":\"%s@fiap.com.br\",\"password\":\"segredo123\"}"
                .formatted(username, username);
    }
}
