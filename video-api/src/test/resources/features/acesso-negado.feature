# language: pt
Funcionalidade: Video de um usuario nao e acessivel por outro

  A banca da Fase 4 citou BOLA nominalmente. Ate o B1 a API identificava o dono por um header
  X-Owner-Id, que qualquer cliente escrevia com qualquer valor: bastava trocar o header para
  operar o video alheio. Agora o dono sai do sub do JWT assinado, e estes dois cenarios sao a
  prova de que trocar de identidade nao abre a porta — nos dois verbos que o DoD exige.

  Contexto:
    Dado que "rm368677" esta cadastrado e autenticado
    E que "rm999999" esta cadastrado e autenticado
    E que "rm368677" tem um video registrado

  Cenario: pedir o download do zip de outro usuario e negado
    Quando "rm999999" pede o download do zip desse video
    Entao a resposta e 403 com erro "forbidden"

  Cenario: confirmar o upload de outro usuario e negado
    Quando "rm999999" confirma o upload desse video
    Entao a resposta e 403 com erro "forbidden"
