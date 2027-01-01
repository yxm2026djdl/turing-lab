package com.pocketforge.engine;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;

/**
 * The signing identity used for APKs produced by the IDE.  Keys are generated on the
 * device the first time a project is built and stored in the app's private directory so
 * that later builds can update an already installed app.
 */
public final class SigningKey {

    private final PrivateKey priv;
    /** DER of the self signed certificate. */
    public final byte[] certDer;
    /** DER SubjectPublicKeyInfo of the public key. */
    public final byte[] pubDer;
    public final String sha256Fingerprint;

    private SigningKey(PrivateKey priv, byte[] certDer, byte[] pubDer) throws Exception {
        this.priv = priv;
        this.certDer = certDer;
        this.pubDer = pubDer;
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        this.sha256Fingerprint = Der.hex(md.digest(certDer));
    }

    public static SigningKey loadOrCreate(File dir, String alias) throws Exception {
        File pk8 = new File(dir, alias + ".pk8");
        File crt = new File(dir, alias + ".cert");
        File pub = new File(dir, alias + ".pub");
        if (pk8.isFile() && crt.isFile() && pub.isFile()) {
            try {
                return fromFiles(pk8, crt, pub);
            } catch (Exception ignored) {
                // fall through and regenerate
            }
        }
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048, new SecureRandom());
        KeyPair kp = g.generateKeyPair();
        byte[] cert = selfSigned(kp, "CN=PocketForge " + alias);
        // sanity check before we persist it
        CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(cert));
        dir.mkdirs();
        Io.write(pk8, kp.getPrivate().getEncoded());
        Io.write(crt, cert);
        Io.write(pub, kp.getPublic().getEncoded());
        return new SigningKey(kp.getPrivate(), cert, kp.getPublic().getEncoded());
    }

    private static SigningKey fromFiles(File pk8, File crt, File pub) throws Exception {
        KeyFactory kf = KeyFactory.getInstance("RSA");
        PrivateKey k = kf.generatePrivate(new PKCS8EncodedKeySpec(Io.read(pk8)));
        byte[] cert = Io.read(crt);
        CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(cert));
        return new SigningKey(k, cert, Io.read(pub));
    }

    public byte[] sign(byte[] data) throws Exception {
        Signature s = Signature.getInstance("SHA256withRSA");
        s.initSign(priv);
        s.update(data);
        return s.sign();
    }

    public X509Certificate certificate() throws Exception {
        return (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(certDer));
    }

    /* ---------------------------- X.509 generation ---------------------------- */

    private static byte[] selfSigned(KeyPair kp, String dn) throws Exception {
        byte[] alg = Der.seq(Der.oid("1.2.840.113549.1.1.11"), new byte[]{0x05, 0x00});
        String cn = dn.startsWith("CN=") ? dn.substring(3) : dn;
        byte[] name = Der.seq(Der.set(Der.seq(Der.oid("2.5.4.3"), Der.utf8(cn))));
        long now = System.currentTimeMillis();
        byte[] validity = Der.seq(Der.utc(now - 24L * 3600 * 1000), Der.utc(now + 3650L * 24 * 3600 * 1000));
        byte[] version = new byte[]{(byte) 0xA0, 0x03, 0x02, 0x01, 0x02};
        BigInteger serial = new BigInteger(63, new SecureRandom()).setBit(62);
        byte[] tbs = Der.seq(version, Der.integer(serial), alg, name, validity, name,
                kp.getPublic().getEncoded());
        Signature s = Signature.getInstance("SHA256withRSA");
        s.initSign(kp.getPrivate());
        s.update(tbs);
        return Der.seq(tbs, alg, Der.bitString(s.sign()));
    }
}
