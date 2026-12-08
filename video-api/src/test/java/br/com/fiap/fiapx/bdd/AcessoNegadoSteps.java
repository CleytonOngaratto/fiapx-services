package br.com.fiap.fiapx.bdd;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.anyOf;
import static org.hamcrest.CoreMatchers.is;

import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.Entao;
import io.cucumber.java.pt.Quando;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.HashMap;
import java.util.Map;

// Duas coisas medidas, nesta ordem. (1) Sem anotacao de escopo a suite nem roda: o
// CdiObjectFactory do quarkus-cucumber resolve o glue por CDI.current().select(classe) e lanca
// IllegalArgumentException se nao houver bean. (2) @Dependent compila e falha em execucao com
// "accessToken cannot be null": aquele factory NAO cacheia por cenario, chama select(...).get()
// a cada passo, e @Dependent entrega instancia nova toda vez — o token guardado pelo Dado
// desaparece antes do Quando. @ApplicationScoped e o unico escopo que preserva o estado entre
// passos aqui; o Contexto reestabelece videoId e response a cada cenario.
@ApplicationScoped
public class AcessoNegadoSteps {

    private final Map<String, String> tokens = new HashMap<>();
    private String videoId;
    private Response response;

    @Dado("que {string} esta cadastrado e autenticado")
    public void estaCadastradoEAutenticado(String username) {
        given().contentType(ContentType.JSON)
                .body("{\"username\":\"%s\",\"email\":\"%s@fiap.com.br\",\"password\":\"segredo123\"}"
                        .formatted(username, username))
                .when().post("/auth/register")
                .then().statusCode(anyOf(is(201), is(409)));

        tokens.put(username, given().contentType(ContentType.JSON)
                .body("{\"username\":\"%s\",\"password\":\"segredo123\"}".formatted(username))
                .when().post("/auth/login")
                .then().statusCode(200)
                .extract().path("accessToken"));
    }

    @Dado("que {string} tem um video registrado")
    public void temUmVideoRegistrado(String username) {
        videoId = given().contentType(ContentType.JSON)
                .auth().oauth2(tokens.get(username))
                .body("{\"filename\":\"palestra.mp4\",\"contentType\":\"video/mp4\"}")
                .when().post("/videos")
                .then().statusCode(202)
                .extract().path("videoId");
    }

    @Quando("{string} pede o download do zip desse video")
    public void pedeODownloadDoZip(String username) {
        response = given().auth().oauth2(tokens.get(username))
                .when().get("/videos/%s/download".formatted(videoId));
    }

    @Quando("{string} confirma o upload desse video")
    public void confirmaOUpload(String username) {
        response = given().auth().oauth2(tokens.get(username))
                .when().post("/videos/%s/complete".formatted(videoId));
    }

    @Entao("a resposta e {int} com erro {string}")
    public void aRespostaEComErro(int status, String erro) {
        response.then().statusCode(status).body("error", is(erro));
    }
}
