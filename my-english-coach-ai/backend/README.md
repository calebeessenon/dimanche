# Backend facultatif

Un petit relais sur Cloudflare Workers. Il garde tes clés Claude et Azure, vérifie un jeton, et limite les modèles, la taille et le nombre de requêtes. Il n'enregistre aucune conversation.

Inutile si tu es seul à utiliser l'application : ta clé chiffrée sur le téléphone suffit.

## Déployer

Il faut Node.js 22 et un compte Cloudflare.

```bash
cd backend
npm install
npm test
npx wrangler login
npx wrangler secret put ANTHROPIC_API_KEY
openssl rand -hex 32                      # crée ton jeton, copie-le
npx wrangler secret put APP_TOKEN         # colle le jeton, 24 caractères au minimum
npx wrangler deploy
```

Dans l'application : **Paramètres > Professeur IA > Mon backend**, colle l'adresse `https://...workers.dev` et le jeton (**Clé d'accès du backend**), puis touche **Tester la connexion**.

## Azure par le backend

```bash
npx wrangler secret put AZURE_SPEECH_KEY
```

Renseigne `AZURE_REGION` dans `wrangler.toml`, redéploie, puis active **Clé Azure gérée par mon backend** dans l'application.

## Limite quotidienne

`DAILY_LIMIT` n'agit que si un espace KV est relié :

```bash
npx wrangler kv namespace create USAGE
```

Décommente ensuite le bloc `kv_namespaces` de `wrangler.toml` avec l'identifiant affiché, et redéploie. Ce compteur est indicatif : fixe aussi une limite de dépense sur platform.claude.com.

## Adresses

| Adresse | Rôle |
|---|---|
| `GET /health` | vérifie que le service répond |
| `POST /v1/messages` | relais vers Claude |
| `POST /v1/pronunciation` | relais vers Azure, audio WAV 16 kHz mono |

Pour révoquer un téléphone, change `APP_TOKEN`.
