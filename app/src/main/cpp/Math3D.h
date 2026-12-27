#pragma once
#include <cmath>
#include <cstring>
#include <algorithm>

namespace forge {

constexpr float PI = 3.14159265358979323846f;
inline float deg2rad(float d) { return d * PI / 180.0f; }

// Keep rotation degrees cleanly wrapped in [0.0, 360.0)
inline float wrapAngle360(float d) {
    float r = std::fmod(d, 360.0f);
    if (r < 0.0f) r += 360.0f;
    if (r >= 359.999f || std::abs(r) < 1e-4f) r = 0.0f;
    return r;
}

struct Vec3 {
    float x = 0.0f, y = 0.0f, z = 0.0f;
    Vec3() = default;
    Vec3(float x_, float y_, float z_) : x(x_), y(y_), z(z_) {}
    Vec3 operator+(const Vec3& o) const { return {x + o.x, y + o.y, z + o.z}; }
    Vec3 operator-(const Vec3& o) const { return {x - o.x, y - o.y, z - o.z}; }
    Vec3 operator*(float s) const { return {x * s, y * s, z * s}; }
    Vec3 operator/(float s) const { return {x / s, y / s, z / s}; }
    Vec3& operator+=(const Vec3& o) { x += o.x; y += o.y; z += o.z; return *this; }
    float length() const { return std::sqrt(x * x + y * y + z * z); }
    Vec3 normalized() const {
        float l = length();
        return l > 1e-6f ? Vec3(x / l, y / l, z / l) : Vec3(0, 0, 1);
    }
};

inline float dot(const Vec3& a, const Vec3& b) { return a.x * b.x + a.y * b.y + a.z * b.z; }
inline Vec3 cross(const Vec3& a, const Vec3& b) {
    return {a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x};
}

struct Mat3 {
    float m[9]; // Column-major 3x3 for OpenGL ES 3.0
    Mat3() {
        std::memset(m, 0, sizeof(m));
        m[0] = m[4] = m[8] = 1.0f;
    }
    Vec3 transformDir(const Vec3& v) const {
        return {
            m[0] * v.x + m[3] * v.y + m[6] * v.z,
            m[1] * v.x + m[4] * v.y + m[7] * v.z,
            m[2] * v.x + m[5] * v.y + m[8] * v.z
        };
    }
};

struct Mat4 {
    float m[16]; // Column-major for OpenGL ES 3.0

    Mat4() { setIdentity(); }
    void setIdentity() {
        std::memset(m, 0, sizeof(m));
        m[0] = m[5] = m[10] = m[15] = 1.0f;
    }

    static Mat4 identity() { return Mat4(); }

    static Mat4 perspective(float fovDeg, float aspect, float nearZ, float farZ) {
        Mat4 r;
        std::memset(r.m, 0, sizeof(r.m));
        float f = 1.0f / std::tan(deg2rad(fovDeg) * 0.5f);
        r.m[0] = f / std::max(aspect, 0.001f);
        r.m[5] = f;
        r.m[10] = (farZ + nearZ) / (nearZ - farZ);
        r.m[11] = -1.0f;
        r.m[14] = (2.0f * farZ * nearZ) / (nearZ - farZ);
        return r;
    }

    static Mat4 ortho(float left, float right, float bottom, float top, float nearZ, float farZ) {
        Mat4 r = identity();
        r.m[0] = 2.0f / (right - left);
        r.m[5] = 2.0f / (top - bottom);
        r.m[10] = -2.0f / (farZ - nearZ);
        r.m[12] = -(right + left) / (right - left);
        r.m[13] = -(top + bottom) / (top - bottom);
        r.m[14] = -(farZ + nearZ) / (farZ - nearZ);
        r.m[15] = 1.0f;
        return r;
    }

    static Mat4 lookAt(const Vec3& eye, const Vec3& center, const Vec3& up) {
        Vec3 f = (center - eye).normalized();
        Vec3 s = cross(f, up).normalized();
        Vec3 u = cross(s, f);
        Mat4 r = identity();
        r.m[0] = s.x;  r.m[4] = s.y;  r.m[8]  = s.z;
        r.m[1] = u.x;  r.m[5] = u.y;  r.m[9]  = u.z;
        r.m[2] = -f.x; r.m[6] = -f.y; r.m[10] = -f.z;
        r.m[12] = -dot(s, eye);
        r.m[13] = -dot(u, eye);
        r.m[14] = dot(f, eye);
        return r;
    }

    static Mat4 translate(const Vec3& t) {
        Mat4 r = identity();
        r.m[12] = t.x; r.m[13] = t.y; r.m[14] = t.z;
        return r;
    }

    static Mat4 scale(const Vec3& s) {
        Mat4 r = identity();
        r.m[0] = s.x; r.m[5] = s.y; r.m[10] = s.z;
        return r;
    }

    static Mat4 rotateX(float deg) {
        float c = std::cos(deg2rad(deg)), s = std::sin(deg2rad(deg));
        Mat4 r = identity();
        r.m[5] = c; r.m[6] = s; r.m[9] = -s; r.m[10] = c;
        return r;
    }

    static Mat4 rotateY(float deg) {
        float c = std::cos(deg2rad(deg)), s = std::sin(deg2rad(deg));
        Mat4 r = identity();
        r.m[0] = c; r.m[2] = -s; r.m[8] = s; r.m[10] = c;
        return r;
    }

    static Mat4 rotateZ(float deg) {
        float c = std::cos(deg2rad(deg)), s = std::sin(deg2rad(deg));
        Mat4 r = identity();
        r.m[0] = c; r.m[1] = s; r.m[4] = -s; r.m[5] = c;
        return r;
    }

    Mat4 operator*(const Mat4& b) const {
        Mat4 r;
        std::memset(r.m, 0, sizeof(r.m));
        for (int col = 0; col < 4; ++col) {
            for (int row = 0; row < 4; ++row) {
                for (int k = 0; k < 4; ++k) {
                    r.m[col * 4 + row] += m[k * 4 + row] * b.m[col * 4 + k];
                }
            }
        }
        return r;
    }

    Vec3 transformPoint(const Vec3& p) const {
        float x = m[0]*p.x + m[4]*p.y + m[8]*p.z + m[12];
        float y = m[1]*p.x + m[5]*p.y + m[9]*p.z + m[13];
        float z = m[2]*p.x + m[6]*p.y + m[10]*p.z + m[14];
        float w = m[3]*p.x + m[7]*p.y + m[11]*p.z + m[15];
        if (std::abs(w) > 1e-6f) { x /= w; y /= w; z /= w; }
        return {x, y, z};
    }

    // Exact 4x4 matrix inverse (Gauss-Jordan with partial pivoting, safe fallback to identity)
    Mat4 inverse() const {
        double a[4][8];
        for (int r = 0; r < 4; ++r) {
            for (int c = 0; c < 4; ++c) {
                a[r][c] = static_cast<double>(m[c * 4 + r]);
                a[r][c + 4] = (r == c) ? 1.0 : 0.0;
            }
        }
        for (int i = 0; i < 4; ++i) {
            int pivot = i;
            double maxV = std::abs(a[i][i]);
            for (int r = i + 1; r < 4; ++r) {
                if (std::abs(a[r][i]) > maxV) { maxV = std::abs(a[r][i]); pivot = r; }
            }
            if (maxV < 1e-10) return identity();
            if (pivot != i) {
                for (int c = 0; c < 8; ++c) std::swap(a[i][c], a[pivot][c]);
            }
            double diag = a[i][i];
            for (int c = 0; c < 8; ++c) a[i][c] /= diag;
            for (int r = 0; r < 4; ++r) {
                if (r == i) continue;
                double factor = a[r][i];
                for (int c = 0; c < 8; ++c) a[r][c] -= factor * a[i][c];
            }
        }
        Mat4 inv;
        for (int r = 0; r < 4; ++r) {
            for (int c = 0; c < 4; ++c) {
                float v = static_cast<float>(a[r][c + 4]);
                inv.m[c * 4 + r] = std::isfinite(v) ? v : (r == c ? 1.0f : 0.0f);
            }
        }
        return inv;
    }

    // Standard Blender Z-Up Euler XYZ model matrix: T * Rz * Ry * Rx * S
    static Mat4 rotationMatrix(const Vec3& rotDeg) {
        return rotateZ(rotDeg.z) * rotateY(rotDeg.y) * rotateX(rotDeg.x);
    }

    // Exact XYZ Euler decomposition (degrees) for column-major R = Rz * Ry * Rx (handles gimbal lock cleanly)
    static Vec3 decomposeEulerXYZ(const Mat4& r) {
        constexpr float kRad2Deg = 57.295779513f;
        float sy = std::clamp(-r.m[2], -1.0f, 1.0f);
        float ry = std::asin(sy);
        float cy = std::cos(ry);
        float rx, rz;
        if (std::abs(cy) > 1e-4f) {
            rx = std::atan2(r.m[6], r.m[10]);
            rz = std::atan2(r.m[1], r.m[0]);
        } else {
            rz = 0.0f;
            rx = std::atan2(-r.m[9], r.m[5]);
        }
        return {rx * kRad2Deg, ry * kRad2Deg, rz * kRad2Deg};
    }

    static Mat4 modelMatrix(const Vec3& pos, const Vec3& rotDeg, const Vec3& scl) {
        return translate(pos) * rotateZ(rotDeg.z) * rotateY(rotDeg.y) * rotateX(rotDeg.x) * scale(scl);
    }

    // Exact inverse-transpose 3x3 normal matrix for non-uniform scales (prevents outline/normal distortion!)
    static Mat3 normalMatrix(const Vec3& rotDeg, const Vec3& scl) {
        Vec3 invS{
            1.0f / std::max(std::abs(scl.x), 1e-4f),
            1.0f / std::max(std::abs(scl.y), 1e-4f),
            1.0f / std::max(std::abs(scl.z), 1e-4f)
        };
        Mat4 n4 = rotateZ(rotDeg.z) * rotateY(rotDeg.y) * rotateX(rotDeg.x) * scale(invS);
        Mat3 r;
        r.m[0] = n4.m[0]; r.m[1] = n4.m[1]; r.m[2] = n4.m[2];
        r.m[3] = n4.m[4]; r.m[4] = n4.m[5]; r.m[5] = n4.m[6];
        r.m[6] = n4.m[8]; r.m[7] = n4.m[9]; r.m[8] = n4.m[10];
        return r;
    }
};

} // namespace forge
