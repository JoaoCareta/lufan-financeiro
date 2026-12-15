import { counted } from "@finance/shared/domain/plural";
import type { Directory, Profile } from "../domain/administration";
import { DeleteConfirmation } from "./DeleteConfirmation";
import { ProfileEditor } from "./ProfileEditor";
import type { Administration } from "./useAdministration";

type ScreenProps = { directory: Directory; admin: Administration };

export function profileScreen({ directory, admin, profile }: ScreenProps & { profile?: Profile }) {
  const { screen, busy, open, submit } = admin;
  const common = { directory, busy, refusal: admin.refusal("profiles"), onCancel: () => open("profiles") };
  if (screen === "newProfile")
    return (
      <ProfileEditor
        key="newProfile"
        {...common}
        onSave={(data) => void submit({ kind: "profiles", mode: "create", data })}
      />
    );
  if (!profile) return null;
  if (screen === "editProfile")
    return (
      <ProfileEditor
        key={profile.id}
        {...common}
        profile={profile}
        onSave={(data) => void submit({ kind: "profiles", mode: "edit", item: profile, data })}
      />
    );
  if (screen === "deleteProfile")
    return (
      <DeleteConfirmation
        name={profile.name}
        kind="profiles"
        users={profile.members}
        busy={busy}
        confirm={() => void submit({ kind: "profiles", mode: "delete", item: profile })}
        cancel={common.onCancel}
      />
    );
  return null;
}

/** Os perfis da empresa, com quem usa cada um. */
export function ProfilesOverview({ directory, admin }: Readonly<ScreenProps>) {
  const pick = (next: "editProfile" | "deleteProfile", profile: Profile) => {
    admin.setProfile(profile.id);
    admin.open(next);
  };
  return (
    <>
      <div className="ua-heading">
        <div>
          <h2>Perfis de acesso</h2>
          <p>O perfil diz o que cada pessoa que o usa pode ver e fazer.</p>
        </div>
        <div className="ua-tools">
          <button type="button" onClick={() => admin.open("people")}>
            Voltar às pessoas
          </button>
          <button type="button" className="ua-primary" onClick={() => admin.open("newProfile")}>
            Criar perfil
          </button>
        </div>
      </div>
      <div className="ua-cards">
        {directory.profiles.map((profile) => (
          <section className="ua-card" key={profile.id}>
            <h3>{profile.name}</h3>
            {profile.description && <p>{profile.description}</p>}
            <p>
              <small>
                {profile.members ? counted(profile.members, "pessoa", "pessoas") : "Ninguém usa este perfil"}
              </small>
            </p>
            <div className="ua-tools">
              <button type="button" onClick={() => pick("editProfile", profile)}>
                Editar perfil
              </button>
              <button type="button" className="ua-danger" onClick={() => pick("deleteProfile", profile)}>
                Excluir perfil
              </button>
            </div>
          </section>
        ))}
        {!directory.profiles.length && <p>Nenhum perfil cadastrado.</p>}
      </div>
    </>
  );
}
