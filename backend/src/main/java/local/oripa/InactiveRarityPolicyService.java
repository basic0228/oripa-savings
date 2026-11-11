package local.oripa;
import java.util.*;
import java.security.SecureRandom;
import java.util.random.RandomGenerator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import static local.oripa.Api.obj;
/** Internal opt-in storage for inactive proposals/simulations. No controller exposes these writes. */
@Service
class InactiveRarityPolicyService {
 final Db db;final boolean enabled;private final SecureRandom random=new SecureRandom();
 InactiveRarityPolicyService(Db db,@Value("${oripa.inactive-rarity-drafts-enabled:false}")boolean enabled){this.db=db;this.enabled=enabled;}
 void enabled(){if(!enabled)throw new IllegalStateException("INACTIVE_DRAFT_STORAGE_DISABLED");}
 InactiveRarityPolicy.Snapshot persist(UUID catalogPack){enabled();return db.tx(()->{
  var source=db.one("rarityDraftSourcePack",obj("pack",catalogPack));if(source==null)throw new IllegalArgumentException("SOURCE_PACK_UNAVAILABLE");
  var params=obj("pack",catalogPack,"snapshot",source.get("snapshot_id"));var cards=db.list("rarityDraftSourceCards",params);
  var snapshot=InactiveRarityPolicy.prepare(PackRarityMetadata.INSTANCE,catalogPack,source.get("snapshot_id"),cards);
  db.write("inactiveRarityPolicyInsert",obj("id",snapshot.policyId(),"hash",snapshot.snapshotHash(),"canonical",snapshot.canonicalJson()));
  var persisted=load(snapshot.policyId());if(!persisted.equals(snapshot))throw new IllegalStateException("PERSISTED_SNAPSHOT_CONFLICT");return persisted;
 });}
 InactiveRarityPolicy.Snapshot load(UUID id){var row=db.one("inactiveRarityPolicy",obj("id",id));if(row==null)throw new IllegalArgumentException("INACTIVE_POLICY_NOT_FOUND");var snapshot=new InactiveRarityPolicy.Snapshot((UUID)row.get("policy_id"),row.get("snapshot_hash").toString(),row.get("canonical_snapshot").toString());InactiveRarityPolicy.validate(snapshot);return snapshot;}
 InactiveRarityPolicy.Evidence simulate(UUID policy){return simulate(policy,random);}
 InactiveRarityPolicy.Evidence simulate(UUID policy,RandomGenerator rng){enabled();return db.tx(()->{var snapshot=load(policy);var evidence=InactiveRarityPolicy.simulate(snapshot,rng);if(!InactiveRarityPolicy.verify(snapshot,evidence))throw new IllegalStateException("INVALID_SIMULATION_EVIDENCE");db.write("inactiveRaritySimulationInsert",obj("id",evidence.simulationId(),"policy",policy,"hash",evidence.evidenceHash(),"canonical",evidence.canonicalJson()));return evidence;});}
 /** Replay consistency only: a hash is not proof of randomness or author identity. The anchor is loaded by policy ID from append-only storage, never supplied by the evidence author. */
 boolean verify(UUID policy,InactiveRarityPolicy.Evidence evidence){return InactiveRarityPolicy.verify(load(policy),evidence);}
 boolean verifyPersisted(UUID simulationId){var row=db.one("inactiveRaritySimulation",obj("id",simulationId));if(row==null)return false;var evidence=new InactiveRarityPolicy.Evidence(simulationId,row.get("evidence_hash").toString(),row.get("canonical_evidence").toString());return verify((UUID)row.get("policy_id"),evidence);}
}
