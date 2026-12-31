# Revisão 3: pronto para outras pessoas

> Quem usa: qualquer pessoa com Android 12 ou mais novo, com Shizuku, root ou Dhizuku.
> Planejada com o usuário em 2026-12-31. O agente fez as perguntas e as sugestões; as escolhas são do usuário.
> As revisões anteriores ficam como registro. As decisões da seção 2 delas continuam valendo, salvo o que a seção 2 abaixo muda.
> Esta revisão começa depois do fechamento da Revisão 2 (etapa 6 concluída e o teste do usuário registrado em `docs/progresso-r2.md`).

## 1. Objetivo

Deixar o Frostnap fácil de instalar, entender e manter. Em ordem de prioridade:

1. Funcionar com root, sem depender do Shizuku.
2. Congelar com Dhizuku ou como dono do aparelho.
3. Sair do primeiro uso com um perfil funcionando, sem ler documentação.
4. Instalar e atualizar pelo F-Droid ou pelo IzzyOnDroid.
5. Uma versão 1.0 com formato de dados e automações estáveis.

## 2. Decisões fechadas (não rediscutir sem o usuário pedir)

| Tema | Decisão |
|---|---|
| Revisões 1 e 2 | Todas as decisões delas continuam valendo, salvo esta tabela |
| Forma de acesso | O usuário escolhe entre Shizuku, root e Dhizuku. O app sugere a melhor disponível |
| Root | O mesmo serviço privilegiado do Shizuku, iniciado por `su`. Nada de comando em texto por função |
| Dhizuku e dono do aparelho | Só congelar. O Doze precisa de `shell` ou root, e a tela diz isso |
| Ocultar | Entra como terceiro modo de congelar, só com root ou como dono do aparelho |
| Traduções | Inglês e português do Brasil, mantidos no repositório. O Weblate só entra se o usuário abrir o projeto a contribuições |
| F-Droid | Build reproduzível, com o mesmo APK assinado da página de releases |
| Estabilidade | A partir da 1.0, mudança no formato dos dados migra sozinha, e ação de automação removida avisa uma versão antes |
| Fora | Google Play, vários usuários, Island, Xposed, versão paga |

## 3. Ambiente

- Emulador com root: imagem `google_apis` do CI, com `adb root` e um `su` de teste.
- Dhizuku: instalado no emulador e definido como dono do aparelho com `dpm set-device-owner`.
- Conta no GitLab para o pedido ao F-Droid: do usuário.

## 4. Regras novas

1. **Uma interface, três acessos.** O resto do app não sabe qual está em uso; pergunta apenas o que ele consegue fazer.
2. **Trocar de acesso não perde apps.** O que foi congelado por um acesso é descongelado antes da troca, ou continua no registro se o novo puder desfazer.
3. **Nada de acesso trocado sozinho.** Se o escolhido falhar, o app avisa; não usa outro sem o usuário saber.

## 5. Metas verificáveis

| Meta | Como se mede |
|---|---|
| Do primeiro toque ao primeiro perfil em até 6 toques, com o Shizuku pronto | teste `OnboardingTest` |
| Dois builds do mesmo commit iguais byte a byte | `nightly.yml`, job `reproducible` |
| Nenhum problema de acessibilidade em nenhuma tela | grupo `ui` do `ci.yml` |
| Todos os testes de congelar passam nos três acessos | matriz do `ci.yml` |

## 5a. Riscos e o que provar primeiro

| Risco | Prova barata e automática | Etapa que prova |
|---|---|---|
| O serviço privilegiado não sobe pelo `su` com as regras de SELinux | Subir o serviço em um emulador com `su`, em todas as versões | Etapa 1 |
| Apps congelados pelo Dhizuku não podem ser descongelados pelo Shizuku | Congelar com um e descongelar com o outro, nos dois sentidos | Etapa 2 |
| O build do F-Droid sai diferente do nosso | Compilar com a imagem do servidor do F-Droid e comparar | Etapa 4 |

## 6. Etapas

Cada etapa é uma sessão nova do agente, iniciada com a mensagem `iniciar etapa N da revisão 3`. Antes de começar, a sessão confere o "Pronto quando" da etapa anterior (o `AGENTS.md` explica como).

- **[CI]**: conferido no CI do GitHub, com o link da execução.
- **[USUÁRIO]**: o que só o usuário confere, no fechamento.

---

### Etapa 1: root

**Objetivo:** usar tudo do Frostnap em um aparelho com root, sem instalar o Shizuku.

**Provas dos riscos (primeiro)**

- Subir o serviço por `su` e chamar uma função, de API 31 a 37.

**O que fazer**

1. Interface de acesso com as capacidades de cada forma, e o Shizuku atual por trás dela.
2. Início por `su`, com o mesmo serviço e a mesma fila.
3. Volta automática depois de reiniciar o aparelho.
4. Modo ocultar, onde o acesso permite.
5. Matriz de testes com o acesso como mais uma dimensão.

**Pronto quando**

- [ ] [CI] todos os testes da Revisão 1 e da 2 passam com root
- [ ] [CI] negar o root mostra o que fazer e não trava o app
- [ ] [CI] trocar de Shizuku para root mantém perfis e congelados

---

### Etapa 2: Dhizuku e dono do aparelho

**Objetivo:** congelar apps sem precisar reativar nada depois de reiniciar.

**Provas dos riscos (primeiro)**

- Congelar com um acesso e descongelar com outro, em todas as combinações.

**O que fazer**

1. Acesso por Dhizuku, com os modos que ele permite.
2. Acesso como dono do aparelho, com o passo a passo e o aviso dos limites.
3. Funções de Doze escondidas quando o acesso não as permite, com a explicação.

**Pronto quando**

- [ ] [CI] congelar e descongelar passam com Dhizuku e como dono do aparelho
- [ ] [CI] as telas de Doze explicam por que não estão disponíveis
- [ ] [CI] sair do modo dono do aparelho descongela tudo antes

---

### Etapa 3: primeiro uso e traduções

**Objetivo:** instalar, entender e ter um perfil funcionando sem ajuda.

**Provas dos riscos (primeiro)**

- Nenhuma suposição nova.

**O que fazer**

1. Primeiro uso guiado: escolher o acesso, conferir que funciona, criar o primeiro perfil com sugestões.
2. Sugestões com base em apps pouco usados, calculadas no aparelho.
3. Teste que falha quando falta texto em inglês ou em português do Brasil.
4. Revisão completa com leitor de tela, fonte grande e tela larga.

**Pronto quando**

- [ ] [CI] `OnboardingTest` chega ao primeiro perfil em até 6 toques
- [ ] [CI] nenhuma tela corta texto com fonte em 200%
- [ ] [CI] nenhum problema de acessibilidade no relatório
- [ ] nenhum texto da interface existe em um idioma só

---

### Etapa 4: F-Droid e IzzyOnDroid

**Objetivo:** instalar e atualizar pela loja que a pessoa já usa.

**Provas dos riscos (primeiro)**

- Build com a imagem do F-Droid igual ao da página de releases.

**O que fazer**

1. Metadados completos em `fastlane/`, com textos e imagens nos dois idiomas.
2. Receita do F-Droid testada no CI com as ferramentas dele.
3. Pedido de inclusão no IzzyOnDroid e no F-Droid, com o texto pronto para o usuário enviar.
4. Selos no `README.md` quando forem aceitos.

**Pronto quando**

- [ ] [CI] a receita compila e o APK é igual ao publicado
- [ ] [CI] a verificação de metadados passa sem avisos
- [ ] [USUÁRIO] pedidos enviados com a conta dele

---

### Etapa 5: versão 1.0

**Objetivo:** uma versão em que dá para confiar por anos.

**Provas dos riscos (primeiro)**

- Atualizar de cada versão publicada para a 1.0, no ensaio do `release.yml`.

**O que fazer**

1. Fixar o formato dos dados e das automações, com testes de migração de todas as versões.
2. Resolver os relatos abertos que impedem o uso diário.
3. Revisão de segurança do serviço privilegiado e das entradas de fora.
4. Documentação final e notas da versão.

**Pronto quando**

- [ ] [CI] atualização direta de todas as versões publicadas mantém os dados
- [ ] [CI] 7 execuções seguidas do `nightly.yml` sem falha
- [ ] nenhum relato aberto com a etiqueta de prioridade alta
- [ ] [USUÁRIO] uma semana de uso e tag `v1.0.0` criada

---

## 7. Para a Revisão 4 (só registro)

Nada ainda: entra aqui o que aparecer no uso.
