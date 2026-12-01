## Summary

<!-- Describe the change and its motivation. -->

## Related issue

<!-- Link an issue, or write "N/A". -->

## Services and behavior affected

<!-- List service/API/database/frontend impacts. -->

## Verification

- [ ] Backend tests / `mvn -B -f backend/pom.xml verify`
- [ ] Frontend build / `npm ci` and `npm run build`
- [ ] Relevant smoke or Postman checks
- [ ] Documentation and API contracts updated

## Review checklist

- [ ] No secrets, `.env`, generated artifacts, or local database files are included.
- [ ] Schema changes include a migration and preserve existing data.
- [ ] Changes follow the owning team's review and authorization rules.
- [ ] Risks, rollout notes, and follow-up work are documented.
